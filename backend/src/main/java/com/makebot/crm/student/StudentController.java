package com.makebot.crm.student;

import com.makebot.crm.contact.ContactStatus;
import com.makebot.crm.contact.PageResponse;
import com.makebot.crm.common.web.PageableSupport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/students")
@Tag(name = "Students", description = "Manage students and their school and centre links")
public class StudentController {
    private final StudentService service;

    public StudentController(StudentService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "List students")
    public PageResponse<StudentDtos.Response> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long schoolId, @RequestParam(required = false) Long centreId,
            @RequestParam(required = false) String city, @RequestParam(required = false) String grade,
            @RequestParam(required = false) StudentGender gender,
            @RequestParam(defaultValue = "ACTIVE") ContactStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Sort field and direction", example = "name,asc")
            @RequestParam(required = false) String sort) {
        Pageable pageable = PageableSupport.create(page, size, sort, java.util.Set.of("name", "displayName", "city", "createdAt", "email"));
        return service.list(q, schoolId, centreId, city, grade, gender, status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public StudentDtos.Response get(@PathVariable Long id) { return service.response(id); }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @Operation(summary = "Create a student")
    public ResponseEntity<StudentDtos.Response> create(@Valid @RequestBody StudentDtos.Create body,
            Authentication auth, HttpServletRequest request) {
        StudentDtos.Response created = service.create(body, auth, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public StudentDtos.Response update(@PathVariable Long id, @Valid @RequestBody StudentDtos.Update body,
            Authentication auth, HttpServletRequest request) { return service.update(id, body, auth, request); }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> archive(@PathVariable Long id, Authentication auth, HttpServletRequest request) {
        return service.archive(id, auth, request);
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public StudentDtos.Response restore(@PathVariable Long id, Authentication auth, HttpServletRequest request) {
        return service.restore(id, auth, request);
    }

    @PostMapping("/check-duplicates")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public StudentDtos.DuplicateResponse duplicates(@Valid @RequestBody StudentDtos.Create body) {
        return service.duplicates(body);
    }

    @PutMapping("/{id}/centres/{centreId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @Operation(summary = "Link or update a centre")
    public ResponseEntity<Void> linkCentre(@PathVariable Long id, @PathVariable Long centreId,
            @RequestBody(required = false) StudentDtos.CentreLinkRequest body,
            Authentication auth, HttpServletRequest request) {
        service.linkCentre(id, centreId, body, auth, request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}/centres/{centreId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkCentre(@PathVariable Long id, @PathVariable Long centreId,
            Authentication auth, HttpServletRequest request) { service.unlinkCentre(id, centreId, auth, request); }
}
