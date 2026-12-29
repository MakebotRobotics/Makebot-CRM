package com.makebot.crm.franchisee;
import java.time.LocalDate;
import com.makebot.crm.contact.*; import com.makebot.crm.common.web.PageableSupport; import com.makebot.crm.mentor.MentorDtos; import com.makebot.crm.mentor.MentorService; import com.makebot.crm.student.StudentDtos; import com.makebot.crm.student.StudentService; import io.swagger.v3.oas.annotations.*; import io.swagger.v3.oas.annotations.tags.Tag; import jakarta.servlet.http.HttpServletRequest; import jakarta.validation.Valid; import java.net.URI; import java.util.*; import org.springframework.data.domain.*; import org.springframework.http.*; import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.security.core.Authentication; import org.springframework.web.bind.annotation.*; import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
@RestController @RequestMapping("/api/v1/franchisees") @Tag(name="Franchisees",description="Manage franchisees")
public class FranchiseeController {
 private final FranchiseeService service; private final com.makebot.crm.centre.CentreService centres;
 public FranchiseeController(FranchiseeService service,com.makebot.crm.centre.CentreService centres){this.service=service;this.centres=centres;}
 @GetMapping @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')") @Operation(summary="List franchisees") public PageResponse<FranchiseeDtos.Response> list(@RequestParam(required=false)String q,@RequestParam(required=false)String city,@RequestParam(required=false)String state,@RequestParam(required=false)String franchiseTier,@RequestParam(required=false)String territory,@RequestParam(defaultValue="ACTIVE")ContactStatus status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size,@io.swagger.v3.oas.annotations.Parameter(description="Sort field and direction",example="name,asc") @RequestParam(required=false)String sort){return service.list(q,city,state,franchiseTier,territory,status,PageableSupport.create(page,size,sort,Set.of("name","displayName","city","state","createdAt","email")));}
 @GetMapping("/{id}") @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')") public FranchiseeDtos.Response get(@PathVariable Long id){return new FranchiseeMapper().toResponse(service.get(id));}
 @PostMapping @PreAuthorize("hasAnyRole('ADMIN','STAFF')") @Operation(summary="Create a franchisee") public ResponseEntity<FranchiseeDtos.Response> create(@Valid @RequestBody FranchiseeDtos.Create r,Authentication a,HttpServletRequest req){var x=service.create(r,a,req);URI location=ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(x.id()).toUri();return ResponseEntity.created(location).body(x);}
 @PutMapping("/{id}") @PreAuthorize("hasAnyRole('ADMIN','STAFF')") public FranchiseeDtos.Response update(@PathVariable Long id,@Valid @RequestBody FranchiseeDtos.Update r,Authentication a,HttpServletRequest req){return service.update(id,r,a,req);}
 @PostMapping("/{id}/archive") @PreAuthorize("hasRole('ADMIN')") public Map<String,Object> archive(@PathVariable Long id,Authentication a,HttpServletRequest req){return service.archive(id,a,req);}
 @PostMapping("/{id}/restore") @PreAuthorize("hasRole('ADMIN')") public FranchiseeDtos.Response restore(@PathVariable Long id,Authentication a,HttpServletRequest req){return service.restore(id,a,req);}
 @PostMapping("/check-duplicates") @PreAuthorize("hasAnyRole('ADMIN','STAFF')") public List<FranchiseeDtos.Response> duplicates(@Valid @RequestBody FranchiseeDtos.Create r){return service.duplicates(r);}

 @GetMapping("/{id}/centres") @Operation(summary="List operated centres")
 @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
 public PageResponse<com.makebot.crm.centre.CentreDtos.Response> centres(@PathVariable Long id,
     @RequestParam(defaultValue="ACTIVE") ContactStatus status,@RequestParam(defaultValue="0") int page,
     @RequestParam(defaultValue="20") int size,@RequestParam(required=false) String sort){
     service.get(id);
     return centres.list(null,null,null,null,id,status,PageableSupport.create(page,size,sort,Set.of("name","displayName","city","email","createdAt")));
 }
}
