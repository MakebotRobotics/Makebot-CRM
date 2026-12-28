package com.makebot.crm.directory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/directory")
@Tag(name = "Directory selection", description = "Select matching record IDs for bulk operations")
public class DirectoryController {
    private final DirectoryService service;
    public DirectoryController(DirectoryService service) { this.service = service; }

    @PostMapping("/{type}/ids")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
    @Operation(summary = "Find all matching IDs", description = "Returns IDs matching the same filters as the corresponding list endpoint")
    public DirectoryDtos.IdResponse ids(@PathVariable String type, @Valid @RequestBody DirectoryDtos.IdRequest request) {
        return service.ids(type.toLowerCase(Locale.ROOT), request);
    }
}
