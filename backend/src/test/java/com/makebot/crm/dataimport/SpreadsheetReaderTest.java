package com.makebot.crm.dataimport;

import static org.junit.jupiter.api.Assertions.*;
import com.makebot.crm.dataexport.XlsxWriter;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class SpreadsheetReaderTest {
    private final SpreadsheetReader reader = new SpreadsheetReader();

    @Test
    void guessesAliasesAndParsesExcelCsvWithBom() {
        var rows = read("test.csv", "\ufeffFirst Name,Mobile,PIN\r\n\"Riya, Shah\",9876543210,400014\r\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("Riya, Shah", rows.get(1).getFirst());
        assertEquals(Map.of("firstName", 0, "phone", 1), TransferType.STUDENTS.guess(rows.getFirst()));
        assertEquals(Map.of("phone", 1, "pinCode", 2), TransferType.SCHOOLS.guess(rows.getFirst()));
    }

    @Test
    void rejectsBadHeadersCorruptFilesWrongTypeAndRowOrSizeLimits() {
        assertThrows(IllegalArgumentException.class, () -> read("bad.csv", "Name,name\nx,y".getBytes()));
        assertThrows(IllegalArgumentException.class, () -> read("bad.csv", "Name\n\"unfinished".getBytes()));
        assertThrows(IllegalArgumentException.class, () -> read("bad.xlsx", "Name\nDadar".getBytes()));
        assertThrows(IllegalArgumentException.class, () -> read("bad.xls", new byte[1]));
        assertThrows(IllegalArgumentException.class, () -> read("too-big.csv", new byte[10 * 1024 * 1024 + 1]));
        assertThrows(IllegalArgumentException.class, () -> read("rows.csv", ("Name\n" + "Dadar\n".repeat(20_001)).getBytes()));
    }

    @Test
    void readsCachedFormulaAndNormalizesExcelDates() throws Exception {
        var output = new ByteArrayOutputStream();
        try (var workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("Input");
            header.createCell(1).setCellValue("Formula");
            header.createCell(2).setCellValue("Date");
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue(99);
            var formula = row.createCell(1);
            formula.setCellFormula("A2+1");
            formula.setCellValue(42);
            var date = row.createCell(2);
            date.setCellValue(LocalDate.of(2013, 6, 12));
            var style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("m/d/yy"));
            date.setCellStyle(style);
            workbook.write(output);
        }
        assertEquals(List.of("99", "42", "2013-06-12"), read("cached.xlsx", output.toByteArray()).get(1));
    }

    @Test
    void ignoresTrailingBlankExcelCellsButRejectsValuesWithoutHeaders() throws Exception {
        assertEquals(List.of(List.of("First Name", "Email"), List.of("Riya", "riya@example.com"),
                List.of("", "asha@example.com")), read("formatted.xlsx", workbookWithExtraCell(" ")));
        var error = assertThrows(IllegalArgumentException.class,
                () -> read("extra.xlsx", workbookWithExtraCell("unmapped value")));
        assertEquals("Row 2 has more columns than the header.", error.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> read("extra.csv", "Name\nRiya,extra\n".getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] workbookWithExtraCell(String value) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("First Name");
            header.createCell(1).setCellValue("Email");
            var person = sheet.createRow(1);
            person.createCell(0).setCellValue("Riya");
            person.createCell(1).setCellValue("riya@example.com");
            var extra = person.createCell(6);
            extra.setCellStyle(workbook.createCellStyle());
            extra.setCellValue(value);
            sheet.createRow(2).createCell(1).setCellValue("asha@example.com");
            workbook.write(bytes);
        }
        return bytes.toByteArray();
    }

    @Test
    void prefixesAllFormulaLikeText() {
        for (String prefix : List.of("=", "+", "-", "@", "\t", "\r")) {
            assertEquals("'" + prefix + "test", XlsxWriter.safeText(prefix + "test"));
        }
    }

    private List<List<String>> read(String name, byte[] bytes) {
        var rows = new ArrayList<List<String>>();
        reader.read(new MockMultipartFile("file", name, "application/octet-stream", bytes), (row, values) -> rows.add(values));
        return rows;
    }
}
