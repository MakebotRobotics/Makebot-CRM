package com.makebot.crm.mentor;

import com.makebot.crm.contact.ContactStatus;
import com.makebot.crm.contact.PageResponse;
import com.makebot.crm.common.web.PageableSupport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/mentors")
@Tag(name = "Mentors", description = "Manage mentors and their school and centre links")
public class MentorController {
    private final MentorService service;
    public MentorController(MentorService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "List mentors")
    public PageResponse<MentorDtos.Response> list(@RequestParam(required = false) String q,
                                                   @RequestParam(required = false) String city,
                                                   @RequestParam(required = false) String specialisation,
                                                   @RequestParam(required = false) Long schoolId,
                                                   @RequestParam(required = false) Long centreId,
                                                   @RequestParam(defaultValue = "ACTIVE") ContactStatus status,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @Parameter(description = "Sort field and direction", example = "name,asc")
                                                   @RequestParam(required = false) String sort) {
        Pageable pageable = PageableSupport.create(page, size, sort, java.util.Set.of("name", "displayName", "city", "createdAt", "email"));
        return service.list(q, city, specialisation, schoolId, centreId, status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Get a mentor", description = "Includes linked schools and centres with their saved role and start date.")
    public MentorDtos.Response get(@PathVariable Long id) { return service.response(id); }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @Operation(summary = "Create a mentor")
    public ResponseEntity<MentorDtos.Response> create(@Valid @RequestBody MentorDtos.Create body,
                                                       Authentication auth, HttpServletRequest request) {
        MentorDtos.Response response = service.create(body, auth, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public MentorDtos.Response update(@PathVariable Long id, @Valid @RequestBody MentorDtos.Update body,
                                      Authentication auth, HttpServletRequest request) {
        return service.update(id, body, auth, request);
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> archive(@PathVariable Long id, Authentication auth, HttpServletRequest request) {
        return service.archive(id, auth, request);
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public MentorDtos.Response restore(@PathVariable Long id, Authentication auth, HttpServletRequest request) {
        return service.restore(id, auth, request);
    }

    @PostMapping("/check-duplicates")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public List<MentorDtos.Response> duplicates(@Valid @RequestBody MentorDtos.Create body) { return service.duplicates(body); }

    @PutMapping("/{id}/schools/{schoolId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<Void> linkSchool(@PathVariable Long id, @PathVariable Long schoolId,
                                           @Valid @RequestBody(required = false) MentorDtos.LinkRequest body,
                                           Authentication auth, HttpServletRequest request) {
        service.linkSchool(id, schoolId, body, auth, request); return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}/schools/{schoolId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<Void> unlinkSchool(@PathVariable Long id, @PathVariable Long schoolId,
                                             Authentication auth, HttpServletRequest request) {
        service.unlinkSchool(id, schoolId, auth, request); return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/centres/{centreId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<Void> linkCentre(@PathVariable Long id, @PathVariable Long centreId,
                                           @Valid @RequestBody(required = false) MentorDtos.LinkRequest body,
                                           Authentication auth, HttpServletRequest request) {
        service.linkCentre(id, centreId, body, auth, request); return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}/centres/{centreId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<Void> unlinkCentre(@PathVariable Long id, @PathVariable Long centreId,
                                             Authentication auth, HttpServletRequest request) {
        service.unlinkCentre(id, centreId, auth, request); return ResponseEntity.noContent().build();
    }

}
