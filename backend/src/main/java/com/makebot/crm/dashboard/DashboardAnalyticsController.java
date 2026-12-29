package com.makebot.crm.dashboard;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Executive BI analytics")
public class DashboardAnalyticsController {
    private final DashboardAnalyticsService service;

    public DashboardAnalyticsController(DashboardAnalyticsService service) {
        this.service = service;
    }

    @GetMapping("/analytics/overview")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Get dashboard overview metrics and trends")
    public DashboardAnalyticsService.AnalyticsResponse analytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String board,
            @RequestParam(required = false) Long franchiseeId,
            @RequestParam(required = false) String status,
            Authentication authentication) {
        boolean includeAudit = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
        return service.getAnalytics(dateFrom, dateTo, city, state, board, franchiseeId, status, includeAudit);
    }
}
