package com.makebot.crm.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DashboardAnalyticsService {
    private final NamedParameterJdbcTemplate jdbc;

    public DashboardAnalyticsService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Schema(name = "DashboardKpiCard")
    public record KpiCard(long activeCount, long archivedCount, double deltaPercent, List<Long> sparkline) {}

    @Schema(name = "DashboardMonthlyTrend")
    public record MonthlyTrend(String month, long students, long schools, long mentors, long centres, long franchisees) {}

    @Schema(name = "DashboardBreakdownItem")
    public record BreakdownItem(String label, long count) {}

    @Schema(name = "DashboardCentreCoverage")
    public record CentreCoverage(long primaryAssigned, long multipleAssigned, long unassigned) {}

    @Schema(name = "DashboardTopFranchisee")
    public record TopFranchisee(Long id, String name, long centreCount) {}

    @Schema(name = "DashboardDataCompleteness")
    public record DataCompleteness(
            long studentsWithParentPhone,
            long totalStudents,
            long studentsWithSchool,
            long schoolsWithPrimaryContact,
            long totalSchools,
            long centresWithFranchisee,
            long totalCentres,
            long expiringAgreements90d) {}

    @Schema(name = "DashboardRecentContact")
    public record RecentContact(Long id, String type, String name, String city, String status, Instant updatedAt) {}

    @Schema(name = "DashboardTaskItem")
    public record TaskItem(Long id, Long contactId, String title, LocalDate dueDate, String priority, String status, String assignedToName) {}

    @Schema(name = "DashboardAuditItem")
    public record AuditItem(Long id, String action, String entityType, Long entityId, String actorName, Instant createdAt) {}

    @Schema(name = "DashboardSlicerOptions")
    public record SlicerOptions(List<String> cities, List<String> states, List<String> boards) {}

    @Schema(name = "DashboardAnalyticsResponse")
    public record AnalyticsResponse(
            Map<String, KpiCard> kpis,
            List<MonthlyTrend> monthlyTrends,
            List<BreakdownItem> byCity,
            List<BreakdownItem> byBoard,
            List<BreakdownItem> byFranchiseTier,
            List<BreakdownItem> byGradeClass,
            CentreCoverage centreCoverage,
            List<TopFranchisee> topFranchisees,
            DataCompleteness dataCompleteness,
            List<RecentContact> recentContacts,
            List<TaskItem> openOverdueTasks,
            List<AuditItem> recentAudit,
            SlicerOptions slicerOptions) {}

    public AnalyticsResponse getAnalytics(
            LocalDate dateFrom,
            LocalDate dateTo,
            String city,
            String state,
            String board,
            Long franchiseeId,
            String status,
            boolean includeAudit) {
        String effectiveStatus = (status == null || status.isBlank()) ? "ACTIVE" : status.trim().toUpperCase(Locale.ROOT);
        var params = new MapSqlParameterSource()
                .addValue("status", effectiveStatus)
                .addValue("city", blankToNull(city))
                .addValue("state", blankToNull(state))
                .addValue("board", blankToNull(board))
                .addValue("franchiseeId", franchiseeId)
                .addValue("dateFrom", dateFrom != null ? dateFrom.atStartOfDay().atOffset(ZoneOffset.UTC) : null)
                .addValue("dateTo", dateTo != null ? dateTo.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC) : null);

        String baseFilter = """
                WHERE (CAST(:city AS text) IS NULL OR lower(c.city) = lower(:city))
                  AND (CAST(:state AS text) IS NULL OR lower(c.state) = lower(:state))
                  AND (CAST(:dateFrom AS timestamptz) IS NULL OR c.created_at >= :dateFrom)
                  AND (CAST(:dateTo AS timestamptz) IS NULL OR c.created_at < :dateTo)
                  AND (CAST(:board AS text) IS NULL OR EXISTS (
                      SELECT 1 FROM schools sc WHERE sc.contact_id = c.id AND lower(sc.board) = lower(:board)
                  ) OR EXISTS (
                      SELECT 1 FROM students st JOIN schools sc2 ON st.school_id = sc2.contact_id
                      WHERE st.contact_id = c.id AND lower(sc2.board) = lower(:board)
                  ))
                  AND (CAST(:franchiseeId AS bigint) IS NULL OR c.id = :franchiseeId OR EXISTS (
                      SELECT 1 FROM centres ce WHERE ce.contact_id = c.id AND ce.franchisee_id = :franchiseeId
                  ))
                """;

        Map<String, KpiCard> kpis = new LinkedHashMap<>();
        for (var entry : Map.of(
                "students", "STUDENT",
                "schools", "SCHOOL",
                "mentors", "MENTOR",
                "centres", "CENTRE",
                "franchisees", "FRANCHISEE").entrySet()) {
            String key = entry.getKey();
            String type = entry.getValue();
            var p = new MapSqlParameterSource(params.getValues()).addValue("ctype", type);
            long active = queryLong("SELECT count(*) FROM contacts c " + baseFilter + " AND c.contact_type = :ctype AND c.status = 'ACTIVE'", p);
            long archived = queryLong("SELECT count(*) FROM contacts c " + baseFilter + " AND c.contact_type = :ctype AND c.status = 'ARCHIVED'", p);
            List<Long> sparkline = getWeeklySparkline(type, baseFilter, p);
            double delta = computeDelta(sparkline);
            kpis.put(key, new KpiCard(active, archived, delta, sparkline));
        }

        List<MonthlyTrend> monthlyTrends = jdbc.query("""
                SELECT to_char(date_trunc('month', c.created_at), 'YYYY-MM') AS m,
                       count(*) FILTER (WHERE c.contact_type = 'STUDENT') AS students,
                       count(*) FILTER (WHERE c.contact_type = 'SCHOOL') AS schools,
                       count(*) FILTER (WHERE c.contact_type = 'MENTOR') AS mentors,
                       count(*) FILTER (WHERE c.contact_type = 'CENTRE') AS centres,
                       count(*) FILTER (WHERE c.contact_type = 'FRANCHISEE') AS franchisees
                FROM contacts c
                """ + baseFilter + """
                  AND c.status = :status
                  AND c.created_at >= now() - interval '12 months'
                GROUP BY 1 ORDER BY 1
                """, params, (rs, i) -> new MonthlyTrend(
                rs.getString("m"),
                rs.getLong("students"),
                rs.getLong("schools"),
                rs.getLong("mentors"),
                rs.getLong("centres"),
                rs.getLong("franchisees")));

        List<BreakdownItem> byCity = jdbc.query("""
                SELECT coalesce(nullif(btrim(c.city), ''), 'Unspecified') AS label, count(*) AS cnt
                FROM contacts c
                """ + baseFilter + " AND c.status = :status GROUP BY 1 ORDER BY cnt DESC LIMIT 10",
                params, (rs, i) -> new BreakdownItem(rs.getString("label"), rs.getLong("cnt")));

        List<BreakdownItem> byBoard = jdbc.query("""
                SELECT coalesce(nullif(btrim(sc.board), ''), 'Unspecified') AS label, count(*) AS cnt
                FROM contacts c JOIN schools sc ON sc.contact_id = c.id
                """ + baseFilter + " AND c.status = :status GROUP BY 1 ORDER BY cnt DESC LIMIT 10",
                params, (rs, i) -> new BreakdownItem(rs.getString("label"), rs.getLong("cnt")));

        List<BreakdownItem> byFranchiseTier = jdbc.query("""
                SELECT coalesce(nullif(btrim(f.franchise_tier), ''), 'Unspecified') AS label, count(*) AS cnt
                FROM contacts c JOIN franchisees f ON f.contact_id = c.id
                """ + baseFilter + " AND c.status = :status GROUP BY 1 ORDER BY cnt DESC LIMIT 10",
                params, (rs, i) -> new BreakdownItem(rs.getString("label"), rs.getLong("cnt")));

        List<BreakdownItem> byGradeClass = jdbc.query("""
                SELECT coalesce(nullif(btrim(st.grade_class), ''), 'Unspecified') AS label, count(*) AS cnt
                FROM contacts c JOIN students st ON st.contact_id = c.id
                """ + baseFilter + " AND c.status = :status GROUP BY 1 ORDER BY cnt DESC LIMIT 12",
                params, (rs, i) -> new BreakdownItem(rs.getString("label"), rs.getLong("cnt")));

        CentreCoverage centreCoverage = jdbc.query("""
                SELECT
                  count(*) FILTER (WHERE cc.cnt = 1) AS primary_assigned,
                  count(*) FILTER (WHERE cc.cnt > 1) AS multiple_assigned,
                  count(*) FILTER (WHERE cc.cnt = 0) AS unassigned
                FROM (
                  SELECT st.contact_id, count(sc.centre_id) AS cnt
                  FROM contacts c
                  JOIN students st ON st.contact_id = c.id
                  LEFT JOIN student_centres sc ON sc.student_id = st.contact_id
                  """ + baseFilter + " AND c.status = :status GROUP BY st.contact_id) cc",
                params, rs -> rs.next()
                        ? new CentreCoverage(rs.getLong("primary_assigned"), rs.getLong("multiple_assigned"), rs.getLong("unassigned"))
                        : new CentreCoverage(0, 0, 0));

        List<TopFranchisee> topFranchisees = jdbc.query("""
                SELECT f.contact_id, c.display_name, count(ce.contact_id) AS cnt
                FROM franchisees f
                JOIN contacts c ON c.id = f.contact_id
                LEFT JOIN centres ce ON ce.franchisee_id = f.contact_id
                WHERE c.status = 'ACTIVE'
                GROUP BY f.contact_id, c.display_name
                ORDER BY cnt DESC, c.display_name ASC
                LIMIT 8
                """, Map.of(), (rs, i) -> new TopFranchisee(rs.getLong("contact_id"), rs.getString("display_name"), rs.getLong("cnt")));

        DataCompleteness completeness = computeCompleteness(baseFilter, params);

        List<RecentContact> recentContacts = jdbc.query("""
                SELECT c.id, c.contact_type, c.display_name, c.city, c.status, c.updated_at
                FROM contacts c
                """ + baseFilter + " AND c.status = :status ORDER BY c.updated_at DESC LIMIT 15",
                params, (rs, i) -> new RecentContact(
                        rs.getLong("id"),
                        rs.getString("contact_type"),
                        rs.getString("display_name"),
                        rs.getString("city"),
                        rs.getString("status"),
                        rs.getTimestamp("updated_at").toInstant()));

        List<TaskItem> openOverdueTasks = jdbc.query("""
                SELECT t.id, t.contact_id, t.title, t.due_date, t.priority, t.status, u.full_name AS assigned_name
                FROM crm_tasks t
                JOIN users u ON u.id = t.assigned_to
                WHERE t.status = 'OPEN'
                ORDER BY t.due_date ASC, t.id DESC
                LIMIT 15
                """, Map.of(), (rs, i) -> new TaskItem(
                rs.getLong("id"),
                (Long) rs.getObject("contact_id"),
                rs.getString("title"),
                rs.getDate("due_date").toLocalDate(),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getString("assigned_name")));

        List<AuditItem> recentAudit = includeAudit ? jdbc.query("""
                SELECT a.id, a.action, a.entity_type, a.entity_id, coalesce(u.full_name, 'System') AS actor_name, a.created_at
                FROM audit_logs a
                LEFT JOIN users u ON u.id = a.user_id
                ORDER BY a.created_at DESC
                LIMIT 15
                """, Map.of(), (rs, i) -> new AuditItem(
                rs.getLong("id"),
                rs.getString("action"),
                rs.getString("entity_type"),
                (Long) rs.getObject("entity_id"),
                rs.getString("actor_name"),
                rs.getTimestamp("created_at").toInstant())) : List.of();

        SlicerOptions slicerOptions = new SlicerOptions(
                jdbc.queryForList("SELECT DISTINCT btrim(city) FROM contacts WHERE city IS NOT NULL AND btrim(city) <> '' ORDER BY 1", Map.of(), String.class),
                jdbc.queryForList("SELECT DISTINCT btrim(state) FROM contacts WHERE state IS NOT NULL AND btrim(state) <> '' ORDER BY 1", Map.of(), String.class),
                jdbc.queryForList("SELECT DISTINCT btrim(board) FROM schools WHERE board IS NOT NULL AND btrim(board) <> '' ORDER BY 1", Map.of(), String.class));

        return new AnalyticsResponse(
                kpis,
                monthlyTrends,
                byCity,
                byBoard,
                byFranchiseTier,
                byGradeClass,
                centreCoverage,
                topFranchisees,
                completeness,
                recentContacts,
                openOverdueTasks,
                recentAudit,
                slicerOptions);
    }

    private DataCompleteness computeCompleteness(String baseFilter, MapSqlParameterSource params) {
        long totalStudents = queryLong("SELECT count(*) FROM contacts c JOIN students st ON st.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE'", params);
        long studentsWithParentPhone = queryLong("SELECT count(*) FROM contacts c JOIN students st ON st.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE' AND nullif(btrim(st.parent_phone), '') IS NOT NULL", params);
        long studentsWithSchool = queryLong("SELECT count(*) FROM contacts c JOIN students st ON st.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE' AND st.school_id IS NOT NULL", params);
        long totalSchools = queryLong("SELECT count(*) FROM contacts c JOIN schools sc ON sc.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE'", params);
        long schoolsWithPrimary = queryLong("""
                SELECT count(DISTINCT c.id) FROM contacts c
                JOIN schools sc ON sc.contact_id = c.id
                JOIN school_contact_persons scp ON scp.school_id = sc.contact_id AND scp.is_primary = true
                """ + baseFilter + " AND c.status = 'ACTIVE'", params);
        long totalCentres = queryLong("SELECT count(*) FROM contacts c JOIN centres ce ON ce.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE'", params);
        long centresWithFranchisee = queryLong("SELECT count(*) FROM contacts c JOIN centres ce ON ce.contact_id = c.id " + baseFilter + " AND c.status = 'ACTIVE' AND ce.franchisee_id IS NOT NULL", params);
        long expiring90d = queryLong("""
                SELECT count(*) FROM contacts c JOIN franchisees f ON f.contact_id = c.id
                """ + baseFilter + " AND c.status = 'ACTIVE' AND f.agreement_end_date BETWEEN current_date AND (current_date + interval '90 days')", params);
        return new DataCompleteness(
                studentsWithParentPhone,
                totalStudents,
                studentsWithSchool,
                schoolsWithPrimary,
                totalSchools,
                centresWithFranchisee,
                totalCentres,
                expiring90d);
    }

    private List<Long> getWeeklySparkline(String ctype, String baseFilter, MapSqlParameterSource p) {
        return jdbc.query("""
                WITH weeks AS (
                  SELECT generate_series(0, 11) AS w
                )
                SELECT count(c.id) AS cnt
                FROM weeks
                LEFT JOIN contacts c ON c.contact_type = :ctype
                  AND c.status = 'ACTIVE'
                  AND c.created_at >= date_trunc('week', now()) - (weeks.w || ' weeks')::interval
                  AND c.created_at < date_trunc('week', now()) - ((weeks.w - 1) || ' weeks')::interval
                GROUP BY weeks.w
                ORDER BY weeks.w DESC
                """, p, (ResultSet rs, int i) -> rs.getLong("cnt"));
    }

    private double computeDelta(List<Long> sparkline) {
        if (sparkline.size() < 8) return 0.0;
        long recent4 = sparkline.subList(8, 12).stream().mapToLong(Long::longValue).sum();
        long prev4 = sparkline.subList(4, 8).stream().mapToLong(Long::longValue).sum();
        if (prev4 == 0) return recent4 > 0 ? 100.0 : 0.0;
        return Math.round(((recent4 - prev4) * 1000.0) / prev4) / 10.0;
    }

    private long queryLong(String sql, MapSqlParameterSource params) {
        Long val = jdbc.queryForObject(sql, params, Long.class);
        return val != null ? val : 0L;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
