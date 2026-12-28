package com.makebot.crm.directory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Read-only dashboard totals and recent records")
public class DashboardController {
    private final DirectoryService service;
    public DashboardController(DirectoryService service) { this.service = service; }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Get dashboard summary")
    public DirectoryDtos.DashboardSummary summary() { return service.dashboard(); }
}
