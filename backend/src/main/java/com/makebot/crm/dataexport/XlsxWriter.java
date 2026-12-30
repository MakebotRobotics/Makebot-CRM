package com.makebot.crm.dataexport;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

public final class XlsxWriter {
    private final Sheet sheet;
    private final CellStyle date;
    private int row;

    private XlsxWriter(SXSSFWorkbook workbook, List<String> headers) {
        sheet = workbook.createSheet("Records");
        date = workbook.createCellStyle();
        date.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
        sheet.createFreezePane(0, 1);
        var header = sheet.createRow(row++);
        for (int i = 0; i < headers.size(); i++) {
            header.createCell(i).setCellValue(safeText(headers.get(i)));
            sheet.setColumnWidth(i, Math.min(42, Math.max(16, headers.get(i).length() + 4)) * 256);
        }
    }

    public static void write(OutputStream out, List<String> headers, Consumer<XlsxWriter> rows) throws IOException {
        try (var workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            rows.accept(new XlsxWriter(workbook, headers));
            workbook.write(out);
        }
    }

    public void row(List<?> values) {
        var target = sheet.createRow(row++);
        for (int i = 0; i < values.size(); i++) {
            Object value = values.get(i);
            if (value == null) continue;
            var cell = target.createCell(i);
            if (value instanceof LocalDate day) {
                cell.setCellValue(day);
                cell.setCellStyle(date);
            } else if (value instanceof java.sql.Date day) {
                cell.setCellValue(day.toLocalDate());
                cell.setCellStyle(date);
            } else {
                cell.setCellValue(safeText(value.toString()));
            }
        }
    }

    public static String safeText(String value) {
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return value.length() > 32767 ? value.substring(0, 32767) : value;
    }
}
