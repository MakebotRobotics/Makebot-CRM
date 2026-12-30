package com.makebot.crm.dataexport;

import com.makebot.crm.dataimport.TransferType;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/v1/exports")
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
class ExportController {
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final ExportService exports;

    ExportController(ExportService exports) { this.exports = exports; }

    @PostMapping
    ResponseEntity<StreamingResponseBody> export(@RequestBody ExportService.Request body, Authentication actor,
                                                  HttpServletRequest request) {
        var plan = exports.prepare(body);
        return file(plan.type().key() + "-" + LocalDate.now(ZoneOffset.UTC) + ".xlsx",
                out -> exports.write(plan, actor, request, out));
    }

    @GetMapping("/template/{type}")
    ResponseEntity<byte[]> template(@PathVariable String type) throws IOException {
        var entity = TransferType.parse(type);
        // A two-row template is small. Return it on the original authenticated request.
        var output = new ByteArrayOutputStream();
        exports.template(entity, output);
        byte[] workbook = output.toByteArray();
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + entity.key() + "-template.xlsx")
                .contentLength(workbook.length).body(workbook);
    }

    private static ResponseEntity<StreamingResponseBody> file(String name, StreamingResponseBody body) {
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + name).body(body);
    }
}
