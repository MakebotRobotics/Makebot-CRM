package com.makebot.crm.crm;

import com.makebot.crm.common.exception.BusinessRuleException;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class AnalyticsService {
    private final NamedParameterJdbcTemplate db;
    private final CrmService crm;
    public AnalyticsService(NamedParameterJdbcTemplate db, CrmService crm){this.db=db;this.crm=crm;}

    public List<Map<String,Object>> leads(){
        return db.getJdbcTemplate().queryForList("""
            select c.id, c.display_name as name, lower(c.contact_type)||'s' as type,
                   c.stage, coalesce(c.priority,'UNSPECIFIED') as priority,
                   coalesce(c.lead_source,'UNKNOWN') as source,
                   coalesce(u.full_name,'Unassigned') as owner, coalesce(nullif(c.city,''),'Unknown') as city,
                   coalesce(nullif(c.state,''),'Unknown') as state,
                   current_date - c.created_at::date as age, c.updated_at as updated,
                   case when tasks.due < current_date then 'Overdue'
                        when tasks.due = current_date then 'Due today'
                        when tasks.due > current_date then 'Upcoming' else 'No next task' end as followup
            from contacts c left join users u on u.id=c.assigned_to_user_id
            left join lateral (select min(t.due_date) due from crm_tasks t
                               where t.contact_id=c.id and t.status='OPEN') tasks on true
            where c.status='ACTIVE' and c.stage<>'ACTIVE_CLIENT'
              and c.created_at >= current_date - 359 and c.created_at < current_date + 1
            order by c.updated_at desc,c.id desc
            """);
    }

    public record Slicers(LocalDate dateFrom,LocalDate dateTo,String city,String state,String board,
                          Long franchiseeId,com.makebot.crm.contact.ContactStatus status,
                          String franchiseTier,String grade,String coverage) {}

    // A person connects a school to its centres. Direct rows also retain organisations
    // without members. EXISTS avoids inflating counts when a person has several links.
    private static final String BASE="""
        with membership as (
            select s.contact_id person,s.school_id school,sc.centre_id centre,s.grade_class grade
            from students s left join student_centres sc on sc.student_id=s.contact_id and sc.left_on is null
            union all
            select m.contact_id,ms.school_id,mc.centre_id,null from mentors m
            left join mentor_schools ms on ms.mentor_id=m.contact_id
            left join mentor_centres mc on mc.mentor_id=m.contact_id
            union all select null,contact_id,null,null from schools
            union all select null,null,contact_id,null from centres
        ), paths as (
            select m.*,ce.franchisee_id franchise from membership m left join centres ce on ce.contact_id=m.centre
            union all select null,null,null,null,contact_id from franchisees
        ), coverage as (
            select student_id,count(*) n,bool_or(is_primary) main from student_centres where left_on is null group by student_id
        ), dimensions as (
            select p.*,s.board,f.franchise_tier tier,
               case when cv.n>1 then 'Multiple' when cv.main then 'Primary assigned'
                    when cv.n=1 then 'Single non-primary' else 'Unassigned' end coverage
            from paths p left join schools s on s.contact_id=p.school
            left join franchisees f on f.contact_id=p.franchise
            left join coverage cv on cv.student_id=p.person
        ), matched as (
            select distinct unnest(array[person,school,centre,franchise]) id from dimensions where true
        """;
    private static final String CONTACTS="""
        ), base as (
            select c.*,lower(c.contact_type)||'s' kind,(c.created_at at time zone 'UTC')::date created_day,
                s.parent_phone,s.school_id,s.grade_class,s.gender,s.parent_name,s.parent_email,
                sc.board,f.franchise_tier,f.territory,f.agreement_end_date,ce.franchisee_id,ce.centre_type,m.specialisation,
                case when cv.n>1 then 'Multiple' when cv.main then 'Primary assigned'
                     when cv.n=1 then 'Single non-primary' else 'Unassigned' end coverage
            from contacts c join matched x on c.id=x.id
            left join students s on s.contact_id=c.id left join schools sc on sc.contact_id=c.id
            left join centres ce on ce.contact_id=c.id left join mentors m on m.contact_id=c.id
            left join franchisees f on f.contact_id=c.id left join coverage cv on cv.student_id=c.id
            where true
        """;
    private static class Scope {
        final Map<String,Object> args=new HashMap<>();
        String sql=BASE;
        void match(String column,String key,String value){
            if(value!=null&&!value.isBlank()){
                sql+=" and lower("+column+")=lower(:"+key+")";
                args.put(key,value.trim());
            }
        }
        Scope(Slicers f){
            LocalDate end=f.dateTo()==null?LocalDate.now(ZoneOffset.UTC):f.dateTo();
            LocalDate start=f.dateFrom()==null?end.minusDays(29):f.dateFrom();
            if(start.isAfter(end))throw new IllegalArgumentException("Start date must not follow end date");
            args.put("start",start);args.put("endDate",end);
            args.put("previous",start.minusDays(ChronoUnit.DAYS.between(start,end)+1));
            match("board","board",f.board());match("tier","tier",f.franchiseTier());
            match("grade","grade",f.grade());match("coverage","coverage",f.coverage());
            if(f.coverage()!=null&&!f.coverage().isBlank())sql+=" and person in (select contact_id from students)";
            if(f.franchiseeId()!=null){sql+=" and franchise=:fid";args.put("fid",f.franchiseeId());}
            sql+=CONTACTS;
            match("c.city","city",f.city());match("c.state","state",f.state());
            sql+="), period as (select * from base where created_day<=:endDate"+(f.dateFrom()==null?"":" and created_day>=:start")+
                 "), chosen as (select * from period where status=:status) ";
            args.put("status",Objects.toString(f.status(),"ACTIVE"));
        }
    }
    private List<Map<String,Object>> rows(Scope s,String query){return db.queryForList(s.sql+query,s.args);}
    public Object dashboard(Slicers filters,Authentication auth){
        Scope s=new Scope(filters);
        var results=new LinkedHashMap<String,Object>();
        s.args.put("actor",crm.actor(auth));
        results.put("kpis",rows(s,"""
            select kind,count(*) filter(where status='ACTIVE') active,count(*) filter(where status='ARCHIVED') archived
            from period group by kind
            """));
        results.put("deltas",rows(s,"""
            select kind,count(*) filter(where created_day>=:start) as current,count(*) filter(where created_day<:start) previous
            from base where status=:status and created_day between :previous and :endDate group by kind
            """));
        results.put("weeks",rows(s,"""
            select kind,((cast(:endDate as date)-created_day)/7) bucket,count(*) total from chosen
            where created_day>cast(:endDate as date)-84 group by kind,bucket
            """));
        results.put("months",rows(s,"select kind,to_char(created_day,'YYYY-MM') label,count(*) total from chosen group by kind,label order by label"));
        for(String col:List.of("city","board","franchise_tier","grade_class","coverage")){
            String predicate=col.equals("coverage")?"kind='students'":col+" is not null and btrim("+col+")<>''";
            results.put(col,rows(s,"select "+col+" label,count(*) total from chosen where "+predicate+" group by 1 order by total desc,1"));
        }
        results.put("top",rows(s,"""
            select f.id,f.display_name label,count(*) total from chosen c join contacts f on f.id=c.franchisee_id
            group by f.id order by total desc,f.id limit 10
            """));
        results.put("health",db.queryForMap(s.sql+"""
            select count(*) filter(where btrim(parent_phone)<>'') phone,
                   count(school_id) school,
                   count(*) filter(where exists(select from school_contact_persons p where p.school_id=c.id and p.is_primary)) person,
                   count(franchisee_id) franchise,
                   count(*) filter(where agreement_end_date between current_date and current_date+90) expiring
            from chosen c
            """,s.args));
        results.put("recent",rows(s,"select id,kind,display_name name,city,stage,updated_at \"time\",created_at \"createdAt\" from chosen order by updated_at desc,id desc limit 20"));
        results.put("activities",rows(s,"select c.id,c.kind,c.display_name name,a.summary,a.occurred_at \"time\" from contact_activities a join chosen c on c.id=a.contact_id order by a.occurred_at desc limit 20"));
        results.put("tasks",rows(s,CrmService.TASKS+"""
            where t.assigned_to=:actor and t.status='OPEN' and (t.contact_id in (select id from chosen)
            or (t.contact_id is null and :includeGeneral)) order by t.due_date,t.id
            """.replace(":includeGeneral",filters.equals(new Slicers(null,null,null,null,null,null,null,null,null,null))?"true":"false")));
        if(auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")))
            results.put("audit",rows(s,"""
                select c.id,c.kind,c.display_name name,a.action,a.user_email actor,a.created_at "time"
                from audit_logs a join chosen c on c.id=a.entity_id where a.entity_type=c.contact_type
                or a.entity_type in ('ACTIVITY','CONTACT_TASK','MENTOR_SCHOOL','MENTOR_CENTRE','STUDENT_CENTRE')
                order by a.created_at desc limit 20
                """));
        var metrics=new LinkedHashMap<String,Object>();
        for(String kind:List.of("students","schools","mentors","centres","franchisees")){
            var item=new LinkedHashMap<String,Object>();
            long[] spark=new long[12];
            for(String field:List.of("active","archived","current","previous"))item.put(field,0L);
            for(String series:List.of("kpis","deltas","weeks")){
                for(Object raw:(List<?>)results.get(series)){
                    Map<?,?> row=(Map<?,?>)raw;
                    if(!kind.equals(row.get("kind")))continue;
                    if(series.equals("weeks"))spark[11-((Number)row.get("bucket")).intValue()]=((Number)row.get("total")).longValue();
                    else row.forEach((k,v)->item.put(k.toString(),v));
                }
            }
            long previous=(Long)item.get("previous"),current=(Long)item.get("current");
            item.put("delta",previous==0?null:100.0*(current-previous)/previous);
            item.put("sparkline",spark);
            metrics.put(kind,item);
        }
        results.put("kpis",metrics); results.remove("weeks"); results.remove("deltas");
        return results;
    }

    public Object drill(String type,Slicers filters,Map<String,String> params,boolean ids){
        Scope s=new Scope(filters);
        s.sql+=", filtered as (select * from chosen x where kind=:kind";
        s.args.put("kind",type);
        s.match("centre_type","centreType",params.get("centreType"));
        s.match("specialisation","specialisation",params.get("specialisation"));
        for(String key:List.of("gender","territory"))s.match(key,key,params.get(key));
        if(params.containsKey("schoolId")){
            s.args.put("schoolId",Long.valueOf(params.get("schoolId")));
            s.sql+=" and (school_id=:schoolId or id in (select mentor_id from mentor_schools where school_id=:schoolId))";
        }
        if(params.containsKey("centreId")){
            s.args.put("centreId",Long.valueOf(params.get("centreId")));
            s.sql+=" and id in (select person from membership where centre=:centreId)";
        }
        if(params.containsKey("q")){
            s.args.put("q","%"+params.get("q").trim()+"%");
            s.sql+=" and concat_ws(' ',display_name,email,phone,parent_email,parent_name) ilike :q";
        }
        s.sql+=") ";
        long total=db.queryForObject(s.sql+"select count(*) from filtered",s.args,Long.class);
        if(ids){
            if(total>50000)throw new BusinessRuleException("More than 50000 matching records");
            return Map.of("ids",db.queryForList(s.sql+"select id from filtered",s.args,Long.class),"count",total);
        }
        String sort=params.getOrDefault("sort","name,asc");
        if(!sort.matches("(name|city|email),(asc|desc)"))throw new IllegalArgumentException("Invalid sort field");
        int page=Integer.parseInt(params.getOrDefault("page","0")),size=Integer.parseInt(params.getOrDefault("size","25"));
        if(page<0||size<1||size>100)throw new IllegalArgumentException("Invalid page or size");
        s.args.put("size",size);s.args.put("offset",(long)page*size);
        var content=rows(s,"""
            select id,display_name name,email,phone,city,status,board,franchise_tier "franchiseTier",specialisation,
              centre_type "centreType",(select display_name from contacts where id=x.franchisee_id) "franchiseeName",
              (select display_name from contacts where id=x.school_id) "schoolName",
              (select string_agg(c.display_name,', ') from membership m join contacts c on c.id=m.centre where m.person=x.id) "centreNames"
            from filtered x order by
            """+sort.replace(',',' ')+",id limit :size offset :offset");
        return Map.of("content",content,"totalElements",total,"page",page,"size",size,"totalPages",(total+size-1)/size);
    }
}

