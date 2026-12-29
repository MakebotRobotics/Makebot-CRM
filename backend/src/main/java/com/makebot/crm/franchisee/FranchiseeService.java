package com.makebot.crm.franchisee;
import java.time.LocalDate;
import com.makebot.crm.audit.AuditService; import com.makebot.crm.common.exception.*; import com.makebot.crm.contact.*; import com.makebot.crm.user.UserRepository; import jakarta.servlet.http.HttpServletRequest; import java.time.Instant; import java.util.*; import org.springframework.dao.DataIntegrityViolationException; import org.springframework.data.domain.*; import org.springframework.jdbc.core.JdbcTemplate; import org.springframework.security.core.Authentication; import org.springframework.stereotype.Service; import org.springframework.transaction.annotation.Transactional;
@Service public class FranchiseeService {
 private final FranchiseeRepository franchisees; private final UserRepository users; private final AuditService audit; private final FranchiseeMapper mapper; private final JdbcTemplate jdbc;
 public FranchiseeService(FranchiseeRepository c,UserRepository u,AuditService a,FranchiseeMapper m,JdbcTemplate j){franchisees=c;users=u;audit=a;mapper=m;jdbc=j;}
 public PageResponse<FranchiseeDtos.Response> list(String q,String city,String state,String franchiseTier,String territory,ContactStatus status,Pageable pageable){Page<Franchisee> page=franchisees.findAll(ContactSpecifications.<Franchisee>filter(q, city, state, status)
         .and(ContactSpecifications.matchesText("franchiseTier", franchiseTier))
         .and(ContactSpecifications.matchesText("territory", territory)),pageable);return new PageResponse<>(page.getContent().stream().map(mapper::toResponse).toList(),page.getNumber(),page.getSize(),page.getTotalElements(),page.getTotalPages());}
 public List<Long> matchingIds(String q,String city,String state,String franchiseTier,String territory,ContactStatus status,int max){return franchisees.findAll(ContactSpecifications.<Franchisee>filter(q, city, state, status)
         .and(ContactSpecifications.matchesText("franchiseTier", franchiseTier))
         .and(ContactSpecifications.matchesText("territory", territory)),PageRequest.of(0,max,Sort.by("id").ascending())).stream().map(Franchisee::getId).toList();}
 public Franchisee get(Long id){return franchisees.findById(id).orElseThrow(()->new ResourceNotFoundException("Franchisee not found: "+id));}
 @Transactional public FranchiseeDtos.Response create(FranchiseeDtos.Create r,Authentication auth,HttpServletRequest req){check(r.name(),r.city(),r.franchiseCode(),null);Franchisee c=new Franchisee();apply(c,r);c.setDisplayName(r.name().trim());c.setCreatedBy(currentUser(auth));c.setUpdatedBy(c.getCreatedBy());Franchisee saved=save(c);audit.record("CREATE","FRANCHISEE",saved.getId(),null,values(saved),auth,req);return mapper.toResponse(saved);}
 @Transactional public FranchiseeDtos.Response update(Long id,FranchiseeDtos.Update r,Authentication auth,HttpServletRequest req){Franchisee c=get(id);if(!Objects.equals(c.getVersion(),r.version()))throw new ConcurrentModificationAppException();check(r.name(),r.city(),r.franchiseCode(),id);Map<String,Object> old=values(c);apply(c,r);c.setDisplayName(r.name().trim());c.setUpdatedBy(currentUser(auth));Franchisee saved=save(c);audit.record("UPDATE","FRANCHISEE",id,old,values(saved),auth,req);return mapper.toResponse(saved);}
 @Transactional public Map<String,Object> archive(Long id,Authentication auth,HttpServletRequest req){Franchisee c=get(id);Map<String,Object> old=values(c);c.setStatus(ContactStatus.ARCHIVED);c.setArchivedAt(Instant.now());c.setUpdatedBy(currentUser(auth));save(c);int warning=jdbc.queryForObject("select count(*) from centres x join contacts c on c.id=x.contact_id where x.franchisee_id=? and c.status='ACTIVE'",Integer.class,id);audit.record("ARCHIVE","FRANCHISEE",id,old,values(c),auth,req);return Map.of("id",id,"status",c.getStatus(),"warningActiveCentres",warning);}
 @Transactional public FranchiseeDtos.Response restore(Long id,Authentication auth,HttpServletRequest req){Franchisee c=get(id);check(c.getDisplayName(),c.getCity(),c.getFranchiseCode(),id);c.setStatus(ContactStatus.ACTIVE);c.setArchivedAt(null);c.setUpdatedBy(currentUser(auth));Franchisee saved=save(c);audit.record("RESTORE","FRANCHISEE",id,null,values(saved),auth,req);return mapper.toResponse(saved);}
 public List<FranchiseeDtos.Response> duplicates(FranchiseeDtos.Create r){return franchisees.findDuplicate(r.name().trim(),clean(r.city()),clean(r.franchiseCode()),ContactStatus.ACTIVE).stream().map(mapper::toResponse).toList();}
 private static String clean(String s){return s==null||s.isBlank()?null:s.trim();}
 private void check(String name,String city,String code,Long id){
     franchisees.findDuplicate(name.trim(),clean(city),clean(code),ContactStatus.ACTIVE).stream()
         .filter(x->!x.getId().equals(id)).findFirst().ifPresent(x->{throw new DuplicateException(x.getId());});
 }
 private Franchisee save(Franchisee c){try{return franchisees.saveAndFlush(c);}catch(DataIntegrityViolationException e){throw new DuplicateException(null);}}
 private com.makebot.crm.user.User currentUser(Authentication a){return users.findByEmailIgnoreCase(a.getName()).orElseThrow(()->new ResourceNotFoundException("Logged-in user not found"));}
 private void apply(Franchisee c,FranchiseeDtos.Create r){
     if(r.agreementStartDate()!=null && r.agreementEndDate()!=null && r.agreementEndDate().isBefore(r.agreementStartDate()))
         throw new IllegalArgumentException("Agreement end must not precede start");
     c.setLegalEntityName(clean(r.legalEntityName()));
     c.setOwnerName(clean(r.ownerName()));
     c.setFranchiseCode(clean(r.franchiseCode()));
     c.setTerritory(clean(r.territory()));
     c.setGstin(clean(r.gstin()));
     c.setPan(clean(r.pan()));
     c.setOnboardingDate(r.onboardingDate());
     c.setAgreementStartDate(r.agreementStartDate());
     c.setAgreementEndDate(r.agreementEndDate());
     c.setFranchiseTier(clean(r.franchiseTier()));
     c.setEmail(r.email());c.setPhone(r.phone());c.setAddressLine(r.address());c.setCity(clean(r.city()));c.setState(r.state());c.setPostalCode(r.pinCode());c.setNotes(r.notes());
     if (r.customFields() != null) {
         c.setCustomFields(r.customFields());
     }
 }
 private void apply(Franchisee c,FranchiseeDtos.Update r){apply(c,new FranchiseeDtos.Create(r.name(),r.email(),r.phone(),r.address(),r.city(),r.state(),r.pinCode(),r.legalEntityName(),r.ownerName(),r.franchiseCode(),r.territory(),r.gstin(),r.pan(),r.onboardingDate(),r.agreementStartDate(),r.agreementEndDate(),r.franchiseTier(),r.notes(),r.customFields()));}
 private Map<String,Object> values(Franchisee c){return Map.of("id",c.getId(),"name",c.getDisplayName(),"email",Objects.toString(c.getEmail(),""),"city",Objects.toString(c.getCity(),""),"status",c.getStatus().name());} private String norm(String x){return x==null?null:x.trim().toLowerCase();}
}
