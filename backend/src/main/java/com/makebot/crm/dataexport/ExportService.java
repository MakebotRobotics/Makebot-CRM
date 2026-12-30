package com.makebot.crm.dataexport;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.common.exception.BusinessRuleException;
import com.makebot.crm.dataimport.TransferType;
import com.makebot.crm.directory.DirectoryDtos;
import com.makebot.crm.directory.DirectoryService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
class ExportService {
    static final int LIMIT = 50_000;
    enum Mode { ALL, FILTERED, SELECTED }
    record Request(String type, Mode mode, Map<String, Object> filters, List<Long> ids,
                   List<Long> excludeIds, List<String> columns) {}
    record Plan(TransferType type, Mode mode, List<Long> ids, List<String> columns) {}

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate db;
    private final DirectoryService directory;
    private final AuditService audit;

    ExportService(JdbcTemplate jdbc, NamedParameterJdbcTemplate db, DirectoryService directory, AuditService audit) {
        this.jdbc = jdbc;
        this.db = db;
        this.directory = directory;
        this.audit = audit;
    }

    Plan prepare(Request request) {
        var type = TransferType.parse(request.type());
        if (request.mode() == null) throw new IllegalArgumentException("Choose an export scope.");
        List<String> columns = request.columns() == null ? type.fields() : request.columns();
        if (columns.isEmpty() || !type.exportFields().containsAll(columns) || new HashSet<>(columns).size() != columns.size()) {
            throw new IllegalArgumentException("Choose valid, distinct export columns.");
        }
        List<Long> excluded = safeIds(request.excludeIds());
        List<Long> ids = switch (request.mode()) {
            case FILTERED -> directory.exportIds(type.key(), new DirectoryDtos.IdRequest(request.filters(), excluded)).ids();
            case ALL -> jdbc.queryForList("""
                    select id from contacts where contact_type=? and not (id = any(cast(? as bigint[])))
                    order by id limit 50001
                    """, Long.class, type.discriminator(), array(excluded));
            case SELECTED -> {
                var omitted = new HashSet<>(excluded);
                var selected = safeIds(request.ids()).stream().filter(id -> !omitted.contains(id)).toList();
                yield jdbc.queryForList("""
                        select id from contacts where contact_type=? and id = any(cast(? as bigint[]))
                        order by id limit 50001
                        """, Long.class, type.discriminator(), array(selected));
            }
        };
        if (ids.size() > LIMIT) throw new BusinessRuleException("Export supports at most 50,000 records.");
        return new Plan(type, request.mode(), ids, List.copyOf(columns));
    }

    void write(Plan plan, Authentication actor, HttpServletRequest request, OutputStream out) throws IOException {
        int[] count = {0};
        String projection = plan.columns().stream().map(field -> expression(plan.type(), field)).collect(Collectors.joining(","));
        String sql = "select " + projection + " from contacts c join " + plan.type().key()
                + " r on r.contact_id=c.id where c.id in (:ids) order by c.id";
        XlsxWriter.write(out, plan.columns(), writer -> {
            for (int offset = 0; offset < plan.ids().size(); offset += 1000) {
                var ids = plan.ids().subList(offset, Math.min(offset + 1000, plan.ids().size()));
                db.query(sql, Map.of("ids", ids), rs -> {
                    var items = new ArrayList<Object>();
                    for (int column = 1; column <= plan.columns().size(); column++) items.add(rs.getObject(column));
                    writer.row(items);
                    count[0]++;
                });
            }
            audit.record("EXPORT", "EXPORT_JOB", null, null,
                    Map.of("type", plan.type().key(), "mode", plan.mode().name(), "count", count[0]), actor, request);
        });
    }

    void template(TransferType type, OutputStream out) throws IOException {
        Map<String, Object> example = Map.ofEntries(
                Map.entry("firstName", "Riya"), Map.entry("lastName", "Shah"),
                Map.entry("email", "riya.shah@example.com"), Map.entry("phone", "9876543210"),
                Map.entry("name", switch (type) {
                    case SCHOOLS -> "Greenwood High School";
                    case CENTRES -> "Dadar Learning Centre";
                    case FRANCHISEES -> "West Robotics";
                    default -> "Riya Shah";
                }),
                Map.entry("city", "Mumbai"), Map.entry("state", "Maharashtra"),
                Map.entry("pinCode", "400014"), Map.entry("board", "CBSE"),
                Map.entry("dateOfBirth", LocalDate.of(2013, 6, 12)), Map.entry("gradeClass", "8"),
                Map.entry("gender", "FEMALE"), Map.entry("experienceYears", "5.5"));
        XlsxWriter.write(out, type.fields(), writer -> writer.row(type.fields().stream().map(example::get).toList()));
    }

    private static List<Long> safeIds(List<Long> values) {
        if (values == null) return List.of();
        if (values.size() > 100_001 || values.stream().anyMatch(v -> v == null || v < 1)) {
            throw new IllegalArgumentException("Invalid export record IDs.");
        }
        return values.stream().distinct().toList();
    }

    private static String array(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
    }

    private static String expression(TransferType type, String field) {
        return switch (field) {
            case "name" -> "c.display_name";
            case "address" -> "c.address_line";
            case "pinCode" -> "c.postal_code";
            case "id", "email", "phone", "city", "state", "notes", "status" -> "c." + field;
            case "school", "schoolCity" -> linkExpression(type, true, field.endsWith("City"));
            case "centre", "centreCity" -> linkExpression(type, false, field.endsWith("City"));
            default -> "r." + field.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
        };
    }

    private static String linkExpression(TransferType type, boolean school, boolean city) {
        String value = city ? "related.city" : "related.display_name";
        if (type == TransferType.STUDENTS && school) {
            return "(select " + value + " from contacts related where related.id=r.school_id)";
        }
        String relation = school ? "school" : "centre";
        String person = type == TransferType.STUDENTS ? "student" : "mentor";
        String current = type == TransferType.STUDENTS ? " and links.left_on is null" : "";
        return "(select string_agg(coalesce(" + value + ",''),';' order by related.id) from "
                + person + "_" + relation + "s links join contacts related on related.id=links."
                + relation + "_id where links." + person + "_id=c.id" + current + ")";
    }
}
