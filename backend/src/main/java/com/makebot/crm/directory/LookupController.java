package com.makebot.crm.directory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Locale;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/lookups")
@Tag(name = "Lookups", description = "Small active-record lists for typeahead fields")
public class LookupController {
    private final DirectoryService service;
    public LookupController(DirectoryService service) { this.service = service; }

    @GetMapping("/{type}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Lookup active records")
    public List<DirectoryDtos.LookupItem> lookup(@PathVariable String type,
                                           @RequestParam(required = false) String q,
                                           @Parameter(example = "20") @RequestParam(defaultValue = "20") int limit) {
        return service.lookup(type.toLowerCase(Locale.ROOT), q, limit);
    }
}
