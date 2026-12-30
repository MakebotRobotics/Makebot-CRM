package com.makebot.crm.dataimport;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.zip.ZipFile;
import org.apache.commons.csv.CSVFormat;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.*;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.InputSource;

@Component
public class SpreadsheetReader {
    static final int MAX_ROWS = 20_000;
    private static final int MAX_COLUMNS = 256;
    private static final long MAX_UPLOAD = 10L * 1024 * 1024;
    private static final long MAX_EXPANDED = 64L * 1024 * 1024;
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml";
    static { ZipSecureFile.setMaxEntrySize(MAX_EXPANDED); }

    public void read(MultipartFile file, BiConsumer<Integer, List<String>> target) {
        read(file, 1, target);
    }

    public void read(MultipartFile file, int headerRow, BiConsumer<Integer, List<String>> target) {
        String name = Objects.toString(file.getOriginalFilename(), "").toLowerCase(Locale.ROOT);
        if (!name.endsWith(".xlsx") && !name.endsWith(".csv")) throw bad("Upload an .xlsx or UTF-8 .csv file.");
        if (headerRow < 1 || headerRow > 100 || (name.endsWith(".csv") && headerRow != 1)) {
            throw bad("Choose an Excel header row from 1 to 100. CSV headers must be on row 1.");
        }
        if (file.isEmpty() || file.getSize() > MAX_UPLOAD) throw bad("Upload a nonempty file of at most 10 MB.");
        var guard = new RowGuard(headerRow, target);
        Path path = null;
        try (InputStream input = file.getInputStream()) {
            path = Files.createTempFile("crm-import-", ".upload");
            Files.copy(input, path, StandardCopyOption.REPLACE_EXISTING);
            if (Files.size(path) > MAX_UPLOAD) throw bad("Upload a file of at most 10 MB.");
            if (name.endsWith(".xlsx")) workbook(path, guard);
            else csv(path, guard);
            if (!guard.header) throw bad("No column headers were found on row " + headerRow + ".");
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (ex instanceof UncheckedIOException) throw bad("Invalid or corrupt spreadsheet.");
            if (ex instanceof org.apache.poi.openxml4j.exceptions.InvalidOperationException
                    || ex instanceof org.apache.poi.ooxml.POIXMLException
                    || ex instanceof org.apache.poi.EncryptedDocumentException) {
                throw bad("Invalid, encrypted, or unsupported spreadsheet.");
            }
            throw ex;
        } catch (Exception ex) {
            throw bad("Invalid, encrypted, oversized, or corrupt spreadsheet. Use UTF-8 CSV or a plain .xlsx.");
        } finally {
            if (path != null) {
                try { Files.deleteIfExists(path); } catch (IOException ignored) { path.toFile().deleteOnExit(); }
            }
        }
    }

    private static void csv(Path path, RowGuard guard) throws IOException {
        try (var input = new BufferedInputStream(Files.newInputStream(path))) {
            input.mark(8);
            byte[] prefix = input.readNBytes(8);
            input.reset();
            if (prefix.length >= 2 && ((prefix[0] == 'P' && prefix[1] == 'K') || prefix[0] == (byte) 0xd0)) {
                throw bad("File content does not match UTF-8 CSV.");
            }
            if (prefix.length >= 3 && prefix[0] == (byte) 0xef && prefix[1] == (byte) 0xbb && prefix[2] == (byte) 0xbf) {
                input.skipNBytes(3);
            }
            var decoder = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT);
            try (var parser = CSVFormat.EXCEL.builder().setIgnoreEmptyLines(false).setLenientEof(false).setTrailingData(false).get()
                    .parse(new InputStreamReader(input, decoder))) {
                for (var row : parser) guard.accept(Math.toIntExact(row.getRecordNumber()), row.toList());
            }
        }
    }

    private static void workbook(Path path, RowGuard guard) throws Exception {
        try (var zip = new ZipFile(path.toFile())) {
            long total = 0;
            if (zip.size() > 2048) throw bad("The workbook contains too many parts.");
            for (var entries = zip.entries(); entries.hasMoreElements();) {
                var entry = entries.nextElement();
                long size = entry.getSize();
                if (size < 0 || size > MAX_EXPANDED || (total += size) > MAX_EXPANDED) {
                    throw bad("The expanded workbook is too large.");
                }
                if (entry.getName().toLowerCase(Locale.ROOT).contains("vbaproject")) {
                    throw bad("Macro-enabled workbooks are not supported.");
                }
            }
        }
        try (var pkg = OPCPackage.open(path.toFile(), PackageAccess.READ)) {
            if (pkg.getPartsByContentType(XLSX).size() != 1) throw bad("Only standard .xlsx workbooks are supported.");
            var reader = new XSSFReader(pkg);
            reader.setUseReadOnlySharedStringsTable(true);
            boolean date1904 = workbookSettings(reader);
            var sheets = reader.getSheetsData();
            if (!sheets.hasNext()) throw bad("The workbook has no sheet.");
            try (InputStream sheet = sheets.next()) {
                var xml = XMLHelper.newXMLReader();
                var rows = new XSSFSheetXMLHandler.SheetContentsHandler() {
                    private List<String> cells;
                    private int nextColumn;
                    @Override public void startRow(int row) {
                        cells = new ArrayList<>();
                        nextColumn = 0;
                    }
                    @Override public void cell(String reference, String value, XSSFComment comment) {
                        int column = reference == null ? nextColumn : new CellReference(reference).getCol();
                        nextColumn = column + 1;
                        // Excel may retain blank cells after a column is cleared or formatted.
                        // Only populated cells extend the row; their references preserve interior gaps.
                        if (value == null || value.isBlank()) return;
                        if (column < 0 || column >= MAX_COLUMNS) throw bad("Use at most 256 columns.");
                        while (cells.size() <= column) cells.add("");
                        cells.set(column, value);
                    }
                    @Override public void endRow(int row) { guard.accept(row + 1, cells); }
                };
                var formatter = new DataFormatter(Locale.ROOT) {
                    @Override public String formatRawCellContents(double value, int formatIndex, String format, boolean ignored) {
                        if (DateUtil.isValidExcelDate(value) && DateUtil.isADateFormat(formatIndex, format)) {
                            return DateUtil.getLocalDateTime(value, date1904).toLocalDate().toString();
                        }
                        return super.formatRawCellContents(value, formatIndex, format, date1904);
                    }
                };
                xml.setContentHandler(new XSSFSheetXMLHandler(reader.getStylesTable(), reader.getSharedStringsTable(),
                        rows, formatter, false));
                xml.parse(new InputSource(sheet));
            }
        }
    }

    private static boolean workbookSettings(XSSFReader reader) throws Exception {
        boolean[] uses1904 = {false};
        try (var workbook = reader.getWorkbookData()) {
            var xml = XMLHelper.newXMLReader();
            xml.setContentHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override public void startElement(String uri, String local, String qualified, org.xml.sax.Attributes attrs) {
                    if ("workbookPr".equals(local)) {
                        String dateMode = attrs.getValue("date1904");
                        uses1904[0] = "1".equals(dateMode) || "true".equalsIgnoreCase(dateMode);
                    }
                    if ("workbookProtection".equals(local) && (attrs.getValue("workbookPassword") != null
                            || attrs.getValue("workbookHashValue") != null)) {
                        throw bad("Password-protected workbooks are not supported.");
                    }
                }
            });
            xml.parse(new InputSource(workbook));
        }
        return uses1904[0];
    }

    private static IllegalArgumentException bad(String message) { return new IllegalArgumentException(message); }

    private static final class RowGuard {
        private final BiConsumer<Integer, List<String>> target;
        private final int headerRow;
        private int rows;
        private int width;
        private boolean header;
        RowGuard(int headerRow, BiConsumer<Integer, List<String>> target) {
            this.headerRow = headerRow;
            this.target = target;
        }

        void accept(int number, List<String> raw) {
            if (number < headerRow) return;
            if (raw.size() > MAX_COLUMNS) throw bad("Use at most 256 columns.");
            if (raw.stream().anyMatch(cell -> cell.length() > 4000 || cell.indexOf('\0') >= 0)) {
                throw bad("A cell contains invalid text or more than 4,000 characters.");
            }
            List<String> cells = raw.stream().map(String::strip).toList();
            if (!header) {
                if (number != headerRow || cells.isEmpty() || cells.stream().anyMatch(String::isBlank)
                        || cells.stream().map(s -> s.toLowerCase(Locale.ROOT)).distinct().count() != cells.size()) {
                    throw bad("Row " + headerRow + " must contain nonempty, unique column headers.");
                }
                width = cells.size();
                header = true;
            } else {
                if (++rows > MAX_ROWS) throw bad("Import supports at most 20,000 rows.");
                if (cells.stream().allMatch(String::isBlank)) return;
                if (cells.size() > width) throw bad("Row " + number + " has more columns than the header.");
            }
            target.accept(number, cells);
        }
    }
}
