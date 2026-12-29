package com.makebot.crm.crm;

import com.makebot.crm.crm.CrmDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name="Standalone CRM")
public class CrmController {
    private final CrmService service;
    public CrmController(CrmService service){ this.service=service; }

    @GetMapping("/assignees")
    @Operation(summary="Get assignees")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public Object owners(){
        return service.owners();
    }

    @GetMapping("/contacts/{id}/crm")
    @Operation(summary="Get contacts/{id}/crm")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public Object profile(@PathVariable long id){
        return service.profile(id);
    }

    @PatchMapping("/contacts/{id}/crm")
    @Operation(summary="Patch contacts/{id}/crm")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public Object pipeline(@PathVariable long id, @Valid @RequestBody PipelineRequest body, Authentication auth, HttpServletRequest req){
        return service.pipeline(id,body,auth,req);
    }

    @GetMapping("/contacts/{id}/audit")
    @Operation(summary="Get contacts/{id}/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public Object history(@PathVariable long id){
        return service.history(id);
    }

    @GetMapping("/contacts/{id}/activities")
    @Operation(summary="Get contacts/{id}/activities")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public Object activities(@PathVariable long id){
        return service.activities(id);
    }

    @PostMapping("/contacts/{id}/activities")
    @Operation(summary="Post contacts/{id}/activities")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Object append(@PathVariable long id, @Valid @RequestBody ActivityRequest body, Authentication auth, HttpServletRequest req){
        return service.append(id,body,auth,req);
    }

    @GetMapping("/tasks")
    @Operation(summary="Get tasks")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public Object tasks(@RequestParam(required=false) Long assignedTo, @RequestParam(required=false) TaskStatus status, @RequestParam(required=false) Boolean overdue, @RequestParam(required=false) Long contactId){
        return service.tasks(assignedTo,status,overdue,contactId);
    }

    @PostMapping("/tasks")
    @Operation(summary="Post tasks")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Object createTask(@Valid @RequestBody TaskCreateRequest body, Authentication auth, HttpServletRequest req){
        return service.createTask(body,auth,req);
    }

    @PatchMapping("/tasks/{id}")
    @Operation(summary="Patch tasks/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public Object patchTask(@PathVariable long id, @Valid @RequestBody TaskPatchRequest body, Authentication auth, HttpServletRequest req){
        return service.patchTask(id,body,auth,req);
    }

    @GetMapping("/tags")
    @Operation(summary="Get tags")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    public Object tags(){
        return service.tags();
    }

    @PostMapping("/tags")
    @Operation(summary="Post tags")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Object createTag(@Valid @RequestBody TagCreateRequest body, Authentication auth, HttpServletRequest req){
        return service.createTag(body,auth,req);
    }

    @PostMapping("/directory/{type}/bulk-update")
    @Operation(summary="Post directory/{type}/bulk-update")
    @PreAuthorize("hasRole('ADMIN')")
    public Object bulk(@PathVariable String type, @Valid @RequestBody BulkRequest body, Authentication auth, HttpServletRequest req){
        return service.bulk(type,body,auth,req);
    }
}
