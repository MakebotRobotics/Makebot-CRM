package com.makebot.crm.dataimport;

import com.makebot.crm.dataexport.XlsxWriter;
import java.util.ArrayList;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/v1/imports")
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
class ImportController {
    private final ImportService imports;
    private final ImportStaging staging;

    ImportController(ImportService imports, ImportStaging staging) {
        this.imports = imports;
        this.staging = staging;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ImportStaging.Progress upload(@RequestParam MultipartFile file, @RequestParam String type,
                                  @RequestParam(defaultValue = "1") int headerRow, Authentication actor) {
        return imports.upload(file, type, headerRow, actor);
    }

    @GetMapping("/{id}/columns")
    ImportService.Columns columns(@PathVariable long id, Authentication actor) { return imports.columns(id, actor); }

    @PutMapping("/{id}/mapping")
    ImportService.Columns mapping(@PathVariable long id, @RequestBody ImportService.Mapping body, Authentication actor) {
        return imports.mapping(id, body, actor);
    }

    @PostMapping("/{id}/validate")
    ImportStaging.Progress validateRows(@PathVariable long id, Authentication actor) { return imports.validate(id, actor); }

    @GetMapping("/{id}/preview")
    ImportService.Preview preview(@PathVariable long id, @RequestParam(defaultValue = "") String status,
                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
                                  Authentication actor) {
        return imports.preview(id, status, page, size, actor);
    }

    @PostMapping("/{id}/commit")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ImportStaging.Progress commit(@PathVariable long id, Authentication actor) { return imports.commit(id, actor); }

    @GetMapping("/{id}")
    ImportStaging.Progress progress(@PathVariable long id, Authentication actor) { return imports.progress(id, actor); }

    @GetMapping("/{id}/error-report")
    ResponseEntity<StreamingResponseBody> report(@PathVariable long id, Authentication actor) {
        var headers = new ArrayList<>(imports.job(id, actor, false).headers());
        headers.addAll(java.util.List.of("Row number", "Status", "Reason"));
        StreamingResponseBody body = out -> XlsxWriter.write(out, headers, writer -> {
            int after = 1;
            while (true) {
                var rows = staging.rows(id, after, 200);
                if (rows.isEmpty()) return;
                for (var row : rows) {
                    if (!row.status().equals("ERROR") && !row.status().equals("DUPLICATE")) continue;
                    var cells = new ArrayList<>(row.cells());
                    while (cells.size() < headers.size() - 3) cells.add("");
                    cells.addAll(java.util.List.of(Integer.toString(row.rowNumber()), row.status(), String.join("; ", row.messages())));
                    writer.row(cells);
                }
                after = rows.getLast().rowNumber();
            }
        });
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=import-" + id + "-errors.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(body);
    }
}
