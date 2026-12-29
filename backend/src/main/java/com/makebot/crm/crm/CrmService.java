package com.makebot.crm.crm;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.common.exception.*;
import com.makebot.crm.crm.CrmDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CrmService {
    private final JdbcTemplate db;
    private final AuditService audit;
    public CrmService(JdbcTemplate db, AuditService audit){this.db=db;this.audit=audit;}

    long actor(Authentication auth){
        return db.queryForObject("select id from users where lower(email)=lower(?)",Long.class,auth.getName());
    }
    private void owner(Long id){
        if(id!=null && !db.queryForObject("select exists(select from users where enabled and id=?)",Boolean.class,id))
            throw new BusinessRuleException("Select an enabled user");
    }
    private void contact(long id){
        if(!db.queryForObject("select exists(select from contacts where id=?)",Boolean.class,id))
            throw new ResourceNotFoundException("Contact not found");
    }
    public List<Map<String,Object>> owners(){
        return db.queryForList("select id,full_name as name from users where enabled order by full_name");
    }
    public Map<String,Object> profile(long id){
        contact(id);
        var row=db.queryForMap("""
            select c.stage,c.lost_reason "lostReason",c.priority,c.lead_source "leadSource",c.version,
                c.assigned_to_user_id "assignedToUserId",u.full_name owner,c.contact_type "contactType",
                c.created_at "createdAt",c.updated_at "updatedAt",c.custom_fields::text "customFields"
            from contacts c left join users u on u.id=c.assigned_to_user_id where c.id=?
            """,id);
        row.put("tags",db.queryForList("select t.* from contact_tags ct join tags t on t.id=ct.tag_id where ct.contact_id=? order by name",id));
        return row;
    }
    public Object pipeline(long id,PipelineRequest r,Authentication auth,HttpServletRequest req){
        var old=profile(id);
        owner(r.assignedToUserId());
        int updated=db.update("""
            update contacts set stage=coalesce(?,stage),lost_reason=?,lead_source=?,priority=?,
                assigned_to_user_id=?,updated_by=?,version=version+1 where id=? and version=? and status='ACTIVE'
            """,Objects.toString(r.stage(),null),r.stage()==Stage.LOST_DROPPED?r.lostReason():null,
            Objects.toString(r.leadSource(),null),Objects.toString(r.priority(),null),r.assignedToUserId(),actor(auth),id,r.version());
        if(updated==0)throw new ConcurrentModificationAppException();
        if(r.tagIds()!=null){
            db.update("delete from contact_tags where contact_id=?",id);
            for(long tag:new HashSet<>(r.tagIds())){
                checkTag(tag);
                db.update("insert into contact_tags values(?,?)",id,tag);
            }
        }
        var result=profile(id);
        audit.record("UPDATE",old.get("contactType").toString(),id,old,result,auth,req);
        if(!Objects.equals(old.get("stage"),result.get("stage")))
            append(id,new ActivityRequest(ActivityType.STATUS_CHANGE,"Stage: "+r.stage(),r.lostReason(),null),auth,req);
        return result;
    }
    public Object history(long id){
        contact(id);
        return db.queryForList("""
            select a.id,a.action,a.entity_type "entityType",a.user_email "userEmail",a.created_at "createdAt",
                   a.old_values::text "oldValues",a.new_values::text "newValues"
            from audit_logs a join contacts c on c.id=a.entity_id
            where c.id=? and (a.entity_type=c.contact_type or a.entity_type in ('ACTIVITY','MENTOR_CENTRE','MENTOR_SCHOOL','STUDENT_CENTRE','CONTACT_TASK'))
            order by a.created_at desc,a.id desc
            """,id);
    }
    public Object activities(long id){
        contact(id);
        return db.queryForList("""
            select a.id,a.activity_type "activityType",a.summary,a.details,a.occurred_at "occurredAt",
                u.full_name "createdBy",a.created_at "createdAt"
            from contact_activities a join users u on u.id=a.created_by where contact_id=?
            order by occurred_at desc,a.id desc
            """,id);
    }
    public Object append(long id,ActivityRequest r,Authentication auth,HttpServletRequest req){
        contact(id);
        Long key=db.queryForObject("""
            insert into contact_activities(contact_id,activity_type,summary,details,occurred_at,created_by)
            values(?,?,?,?,?,?) returning id
            """,Long.class,id,r.activityType().name(),r.summary().trim(),r.details(),
            Timestamp.from(r.occurredAt()==null?Instant.now():r.occurredAt()),actor(auth));
        audit.record("CREATE","ACTIVITY",id,null,Map.of("activityId",key,"summary",r.summary()),auth,req);
        return Map.of("id",key);
    }
    static final String TASKS="""
        select t.id,t.title,t.description,t.status,t.priority,t.version,t.contact_id "contactId",t.assigned_to "assignedTo",
            u.full_name "assignee",t.due_date::text "dueDate",t.completed_at "completedAt",
            (t.status='OPEN' and t.due_date<current_date) overdue,c.display_name "contactName",lower(c.contact_type)||'s' "type"
        from crm_tasks t join users u on u.id=t.assigned_to left join contacts c on c.id=t.contact_id
        """;
    public List<Map<String,Object>> tasks(Long assignedTo,TaskStatus status,Boolean overdue,Long contactId){
        return db.queryForList(TASKS+"""
            where t.assigned_to=coalesce(?,t.assigned_to) and t.status=coalesce(?,t.status)
              and (cast(? as bigint) is null or t.contact_id=?)
              and (cast(? as boolean) is null or (t.status='OPEN' and t.due_date<current_date)=?)
            order by t.due_date,t.id
            """,assignedTo,Objects.toString(status,null),contactId,contactId,overdue,overdue);
    }
    public Object createTask(TaskCreateRequest r,Authentication auth,HttpServletRequest req){
        if(r.contactId()!=null)contact(r.contactId());
        owner(r.assignedTo());
        long id=db.queryForObject("""
            insert into crm_tasks(contact_id,assigned_to,title,description,due_date,priority,created_by)
            values(?,?,?,?,?,?,?) returning id
            """,Long.class,r.contactId(),r.assignedTo(),r.title().trim(),r.description(),r.dueDate(),
            Objects.toString(r.priority(),"MEDIUM"),actor(auth));
        return taskAudit(id,null,auth,req);
    }
    public Object patchTask(long id,TaskPatchRequest r,Authentication auth,HttpServletRequest req){
        owner(r.assignedTo());
        var rows=db.queryForList(TASKS+" where t.id=? for update of t",id);
        if(rows.isEmpty())throw new ResourceNotFoundException("Task not found");
        var old=rows.getFirst();
        if(r.version()!=null&&!r.version().equals(old.get("version")))throw new ConcurrentModificationAppException();
        String status=Objects.toString(r.status(),old.get("status").toString());
        db.update("""
            update crm_tasks set assigned_to=coalesce(?,assigned_to),due_date=coalesce(?,due_date),status=?,
                completed_at=case when ?='COMPLETED' then coalesce(completed_at,now()) end,version=version+1 where id=?
            """,r.assignedTo(),r.dueDate(),status,status,id);
        return taskAudit(id,old,auth,req);
    }
    private Object taskAudit(long id,Map<String,Object> old,Authentication auth,HttpServletRequest req){
        var result=db.queryForMap(TASKS+" where t.id=?",id);
        Long contact=(Long)result.get("contactId");
        audit.record(old==null?"CREATE":"UPDATE",contact==null?"TASK":"CONTACT_TASK",contact==null?id:contact,old,result,auth,req);
        return result;
    }
    public Object tags(){return db.queryForList("select * from tags order by lower(name)");}
    private void checkTag(long tag){
        if(!db.queryForObject("select exists(select from tags where id=?)",Boolean.class,tag))
            throw new BusinessRuleException("Select an existing tag");
    }
    public Object createTag(TagCreateRequest r,Authentication auth,HttpServletRequest req){
        var result=db.queryForMap("insert into tags(name) values(?) returning id,name",r.name().trim());
        audit.record("CREATE","TAG",(Long)result.get("id"),null,result,auth,req);
        return result;
    }

    // One ordered lock set and one audited write per selected row, regardless of page count.
    public Object bulk(String type,BulkRequest r,Authentication auth,HttpServletRequest req){
        if(!Set.of("students","schools","mentors","centres","franchisees").contains(type))
            throw new IllegalArgumentException("Unknown directory type");
        if(java.util.stream.Stream.of(r.tagId(),r.assignedToUserId(),r.stage()).filter(Objects::nonNull).count()!=1)
            throw new IllegalArgumentException("Choose exactly one bulk action");
        owner(r.assignedToUserId());
        if(r.tagId()!=null)checkTag(r.tagId());
        var ids=new TreeSet<>(r.ids());
        String selection=ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        String category=type.substring(0,type.length()-1).toUpperCase(Locale.ROOT);
        long actor=actor(auth);
        int count=db.update("""
            with target as materialized (
                select id,assigned_to_user_id,stage,lost_reason from contacts
                where id=any(string_to_array(?,',')::bigint[]) and contact_type=? and status='ACTIVE'
                order by id for update
            ), tagged as (
                insert into contact_tags select id,cast(? as bigint) from target where cast(? as bigint) is not null
                on conflict do nothing
            ), changed as (
                update contacts c set assigned_to_user_id=coalesce(?,c.assigned_to_user_id),stage=coalesce(?,c.stage),
                  lost_reason=case when cast(? as text) is null then c.lost_reason else ? end,
                  updated_by=?,version=c.version+1 from target x where c.id=x.id
                returning c.id,c.stage,c.lost_reason,c.assigned_to_user_id
            )
            insert into audit_logs(user_id,user_email,action,entity_type,entity_id,old_values,new_values,ip_address)
            select ?,?,'BULK_UPDATE',?,x.id,to_jsonb(x),to_jsonb(y)||jsonb_build_object('tagId',cast(? as bigint)),?
            from target x join changed y using(id)
            """,selection,category,r.tagId(),r.tagId(),r.assignedToUserId(),Objects.toString(r.stage(),null),
            Objects.toString(r.stage(),null),r.stage()==Stage.LOST_DROPPED?r.lostReason():null,actor,
            actor,auth.getName(),category,r.tagId(),req.getRemoteAddr());
        if(count!=ids.size())throw new BusinessRuleException("Selection changed. Refresh and select active records again.");
        return Map.of("count",count);
    }
}
