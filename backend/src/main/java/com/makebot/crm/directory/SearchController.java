package com.makebot.crm.directory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/search")
@Tag(name = "Global search", description = "Search active students, schools, mentors and centres")
public class SearchController {
    private final DirectoryService service;
    public SearchController(DirectoryService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Search the directory")
    public DirectoryDtos.SearchResponse search(@RequestParam String q,
                                               @Parameter(example = "5") @RequestParam(defaultValue = "5") int limit) {
        return service.search(q, limit);
    }
}
