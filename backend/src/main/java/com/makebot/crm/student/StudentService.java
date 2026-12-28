package com.makebot.crm.student;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.centre.Centre;
import com.makebot.crm.centre.CentreRepository;
import com.makebot.crm.common.exception.BusinessRuleException;
import com.makebot.crm.common.exception.ConcurrentModificationAppException;
import com.makebot.crm.common.exception.DuplicateException;
import com.makebot.crm.common.exception.ResourceNotFoundException;
import com.makebot.crm.contact.ContactStatus;
import com.makebot.crm.contact.PageResponse;
import com.makebot.crm.school.School;
import com.makebot.crm.school.SchoolRepository;
import com.makebot.crm.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {
    private final StudentRepository students; private final StudentCentreLinkRepository links;
    private final SchoolRepository schools; private final CentreRepository centres; private final UserRepository users;
    private final AuditService audit; private final StudentMapper mapper;
    public StudentService(StudentRepository students, StudentCentreLinkRepository links, SchoolRepository schools,
                          CentreRepository centres, UserRepository users, AuditService audit, StudentMapper mapper) {
        this.students=students; this.links=links; this.schools=schools; this.centres=centres; this.users=users; this.audit=audit; this.mapper=mapper;
    }
    @Transactional(readOnly = true) public PageResponse<StudentDtos.Response> list(String q, Long schoolId, Long centreId, String city, String grade, StudentGender gender, ContactStatus status, Pageable pageable) {
        Page<Student> page=students.findAll(StudentSpecifications.filter(q,schoolId,centreId,city,grade,gender,status),pageable);
        return new PageResponse<>(page.getContent().stream().map(s->response(s,List.of())).toList(),page.getNumber(),page.getSize(),page.getTotalElements(),page.getTotalPages());
    }
    public List<Long> matchingIds(String q, Long schoolId, Long centreId, String city, String grade,
                                  StudentGender gender, ContactStatus status, int max) {
        return students.findAll(StudentSpecifications.filter(q, schoolId, centreId, city, grade, gender, status),
                org.springframework.data.domain.PageRequest.of(0, max, org.springframework.data.domain.Sort.by("id").ascending()))
                .stream().map(Student::getId).toList();
    }
    public Student get(Long id) { return students.findById(id).orElseThrow(()->new ResourceNotFoundException("Student not found: "+id)); }
    @Transactional(readOnly = true) public StudentDtos.Response response(Long id) { return response(get(id),List.of()); }
    @Transactional public StudentDtos.Response create(StudentDtos.Create r, Authentication auth, HttpServletRequest req) {
        checkEmail(r.email()); List<String> warnings=softWarning(r); Student s=new Student(); apply(s,r); s.setDisplayName(displayName(r.firstName(),r.lastName())); s.setCreatedBy(currentUser(auth)); s.setUpdatedBy(s.getCreatedBy()); s.setSchool(resolveSchool(r.schoolId())); Student saved=save(s);
        for(StudentDtos.CentreInput input:safe(r.centres())) linkCentre(saved.getId(),input,auth,req);
        audit.record("CREATE","STUDENT",saved.getId(),null,values(saved),auth,req); return response(saved,warnings);
    }
    @Transactional public StudentDtos.Response update(Long id, StudentDtos.Update r, Authentication auth, HttpServletRequest req) {
        Student s=get(id); if(!Objects.equals(s.getVersion(),r.version())) throw new ConcurrentModificationAppException(); Map<String,Object> old=values(s); apply(s,r); s.setDisplayName(displayName(r.firstName(),r.lastName())); s.setSchool(resolveSchool(r.schoolId())); s.setUpdatedBy(currentUser(auth)); Student saved=save(s); audit.record("UPDATE","STUDENT",id,old,values(saved),auth,req); return response(saved,List.of());
    }
    @Transactional public Map<String,Object> archive(Long id,Authentication auth,HttpServletRequest req) { Student s=get(id); Map<String,Object> old=values(s); s.setStatus(ContactStatus.ARCHIVED); s.setArchivedAt(Instant.now()); s.setUpdatedBy(currentUser(auth)); save(s); audit.record("ARCHIVE","STUDENT",id,old,values(s),auth,req); return Map.of("id",id,"status",s.getStatus()); }
    @Transactional public StudentDtos.Response restore(Long id,Authentication auth,HttpServletRequest req) { Student s=get(id); Map<String,Object> old=values(s); s.setStatus(ContactStatus.ACTIVE); s.setArchivedAt(null); s.setUpdatedBy(currentUser(auth)); Student saved=save(s); audit.record("RESTORE","STUDENT",id,old,values(saved),auth,req); return response(saved,List.of()); }
    public StudentDtos.DuplicateResponse duplicates(StudentDtos.Create r) { List<StudentDtos.Response> hard=r.email()==null?List.of():students.findActiveByEmail(r.email(),ContactStatus.ACTIVE).stream().map(s->response(s,List.of())).toList(); List<StudentDtos.Response> soft=r.dateOfBirth()==null?List.of():students.findSoftDuplicates(r.firstName(),r.lastName(),r.dateOfBirth(),ContactStatus.ACTIVE).stream().map(s->response(s,List.of())).toList(); return new StudentDtos.DuplicateResponse(hard,soft); }
    @Transactional public void linkCentre(Long studentId, StudentDtos.CentreInput input, Authentication auth, HttpServletRequest req) { Student s=get(studentId); Centre c=centres.findById(input.centreId()).orElseThrow(()->new ResourceNotFoundException("Centre not found: "+input.centreId())); if(c.getStatus()!=ContactStatus.ACTIVE) throw new BusinessRuleException("Archived centres cannot be linked"); if(input.leftOn()!=null&&input.joinedOn()!=null&&input.leftOn().isBefore(input.joinedOn())) throw new BusinessRuleException("leftOn must not be before joinedOn"); for(StudentCentreLink primary:links.findPrimaryByStudentId(studentId)) if(input.primary()&&!primary.getId().getCentreId().equals(input.centreId())) { primary.setPrimary(false); links.saveAndFlush(primary); } StudentCentreLink link=links.findByStudentIdAndCentreId(studentId,input.centreId()).orElse(null); if(link==null) links.save(new StudentCentreLink(s,c,input.primary(),input.joinedOn(),input.leftOn())); else {link.setPrimary(input.primary());link.setJoinedOn(input.joinedOn());link.setLeftOn(input.leftOn());links.saveAndFlush(link);} audit.record("LINK","STUDENT_CENTRE",studentId,null,Map.of("centreId",input.centreId()),auth,req); }
    public void linkCentre(Long studentId, Long centreId, StudentDtos.CentreLinkRequest request, Authentication auth, HttpServletRequest req) { linkCentre(studentId, new StudentDtos.CentreInput(centreId, request != null && request.primary(), request == null ? null : request.joinedOn(), request == null ? null : request.leftOn()), auth, req); }
    @Transactional public void unlinkCentre(Long studentId,Long centreId,Authentication auth,HttpServletRequest req) { get(studentId); links.findByStudentIdAndCentreId(studentId,centreId).ifPresent(links::delete); audit.record("UNLINK","STUDENT_CENTRE",studentId,Map.of("centreId",centreId),null,auth,req); }
    @Transactional(readOnly = true) public PageResponse<StudentDtos.Response> bySchool(Long schoolId,Pageable pageable) { if(!schools.existsById(schoolId))throw new ResourceNotFoundException("School not found: "+schoolId); return page(students.findAll((root,q,cb)->cb.equal(root.get("school").get("id"),schoolId),pageable)); }
    @Transactional(readOnly = true) public PageResponse<StudentDtos.Response> byCentre(Long centreId,Pageable pageable) { if(!centres.existsById(centreId))throw new ResourceNotFoundException("Centre not found: "+centreId); return page(links.findStudentsByCentre(centreId,pageable)); }
    private PageResponse<StudentDtos.Response> page(Page<Student> page){return new PageResponse<>(page.getContent().stream().map(s->response(s,List.of())).toList(),page.getNumber(),page.getSize(),page.getTotalElements(),page.getTotalPages());}
    private StudentDtos.Response response(Student s,List<String> warnings){List<StudentDtos.CentreLink> cs=links.findByStudentId(s.getId()).stream().map(l->new StudentDtos.CentreLink(l.getCentre().getId(),l.getCentre().getDisplayName(),l.isPrimary(),l.getJoinedOn(),l.getLeftOn())).toList();return mapper.toResponse(s,cs,warnings);}
    private void checkEmail(String email){if(email!=null)students.findActiveByEmail(email,ContactStatus.ACTIVE).ifPresent(x->{throw new DuplicateException(x.getId());});}
    private List<String> softWarning(StudentDtos.Create r){return r.dateOfBirth()!=null&&!students.findSoftDuplicates(r.firstName(),r.lastName(),r.dateOfBirth(),ContactStatus.ACTIVE).isEmpty()?List.of("Possible duplicate student with the same name and date of birth"):List.of();}
    private School resolveSchool(Long id){if(id==null)return null;School s=schools.findById(id).orElseThrow(()->new ResourceNotFoundException("School not found: "+id));if(s.getStatus()!=ContactStatus.ACTIVE)throw new BusinessRuleException("Archived schools cannot be assigned");return s;}
    private Student save(Student s){try{return students.saveAndFlush(s);}catch(DataIntegrityViolationException e){throw new DuplicateException(null);}}
    private com.makebot.crm.user.User currentUser(Authentication a){return users.findByEmailIgnoreCase(a.getName()).orElseThrow(()->new ResourceNotFoundException("Logged-in user not found"));}
    private void apply(Student s,StudentDtos.Create r){s.setFirstName(r.firstName().trim());s.setLastName(r.lastName());s.setEmail(r.email());s.setPhone(r.phone());s.setDateOfBirth(r.dateOfBirth());s.setGender(r.gender());s.setGradeClass(r.gradeClass());s.setParentName(r.parentName());s.setParentEmail(r.parentEmail());s.setParentPhone(r.parentPhone());s.setAddressLine(r.address());s.setCity(r.city());s.setState(r.state());s.setNotes(r.notes());s.setCustomFields(new HashMap<>());}
    private void apply(Student s,StudentDtos.Update r){apply(s,new StudentDtos.Create(r.firstName(),r.lastName(),r.email(),r.phone(),r.dateOfBirth(),r.gender(),r.gradeClass(),r.parentName(),r.parentEmail(),r.parentPhone(),r.schoolId(),r.address(),r.city(),r.state(),r.notes(),null));}
    private String displayName(String f,String l){return(f.trim()+(l==null||l.isBlank()?"":" "+l.trim())).trim();}
    private Map<String,Object> values(Student s){return Map.of("id",s.getId(),"name",s.getDisplayName(),"email",Objects.toString(s.getEmail(),""),"status",s.getStatus().name());}
    private List<StudentDtos.CentreInput> safe(List<StudentDtos.CentreInput> x){return x==null?List.of():x;}
}
