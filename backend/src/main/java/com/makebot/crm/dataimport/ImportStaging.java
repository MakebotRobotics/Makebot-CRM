package com.makebot.crm.dataimport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.common.exception.ResourceNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ImportStaging {
    record Job(long id, long owner, TransferType type, String status, List<String> headers,
               Map<String, Integer> mapping, boolean createMissing) {}
    record Row(int rowNumber, List<String> cells, String status, List<String> messages) {}
    record Progress(long id, String type, String status, int total, int processed, int created,
                    int skipped, int errors, Map<String, Integer> counts) {}
    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};
    private static final TypeReference<Map<String, Integer>> MAPPING = new TypeReference<>() {};
    private final JdbcTemplate db;
    private final ObjectMapper mapper;

    ImportStaging(JdbcTemplate db, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public JdbcTemplate jdbc() { return db; }

    Job job(long id, boolean lock) {
        return db.query("select * from import_jobs where id=?" + (lock ? " for update" : ""),
                (rs, i) -> new Job(rs.getLong("id"), rs.getLong("owner_id"),
                        TransferType.parse(rs.getString("entity_type")), rs.getString("status"),
                        decode(rs.getString("headers"), STRINGS), decode(rs.getString("mapping"), MAPPING),
                        rs.getBoolean("create_missing")), id).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Import job not found"));
    }

    List<Row> rows(long id, int after, int limit) {
        return db.query("""
                select row_number,cells,status,messages from import_rows where job_id=? and row_number>?
                order by row_number limit ?
                """, this::read, id, after, limit);
    }

    List<Row> preview(long id, String status, int page, int size) {
        return db.query("""
                select row_number,cells,status,messages from import_rows
                where job_id=? and (?='' or status=?) order by row_number limit ? offset ?
                """, this::read, id, status, status, size, (long) page * size);
    }

    Row next(long id) {
        return db.query("""
                select row_number,cells,status,messages from import_rows
                where job_id=? and status in ('VALID','WARNING') order by row_number limit 1
                """, this::read, id).stream().findFirst().orElse(null);
    }

    void changeRow(long id, int row, String status, List<String> messages) {
        db.update("""
                update import_rows set status=?,messages=cast(? as jsonb)
                where job_id=? and row_number=?
                """, status, encode(messages), id, row);
    }

    Progress progress(Job job) {
        Map<String, Integer> counts = db.query("select status,count(*) from import_rows where job_id=? group by status",
                rs -> {
                    Map<String, Integer> result = new LinkedHashMap<>();
                    while (rs.next()) result.put(rs.getString(1), rs.getInt(2));
                    return result;
                }, job.id());
        int created = counts.getOrDefault("CREATED", 0);
        int skipped = counts.getOrDefault("DUPLICATE", 0);
        int errors = counts.getOrDefault("ERROR", 0);
        return new Progress(job.id(), job.type().key(), job.status(), counts.values().stream().mapToInt(Integer::intValue).sum(),
                created + skipped + errors, created, skipped, errors, counts);
    }

    private Row read(ResultSet rs, int i) throws SQLException {
        return new Row(rs.getInt("row_number"), decode(rs.getString("cells"), STRINGS),
                rs.getString("status"), decode(rs.getString("messages"), STRINGS));
    }

    String encode(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not encode staging data", ex); }
    }

    private <T> T decode(String json, TypeReference<T> type) {
        try { return mapper.readValue(json, type); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not decode staging data", ex); }
    }

    static Map<String, String> fields(Job job, Row row) {
        var data = new LinkedHashMap<String, String>();
        job.mapping().forEach((field, column) -> {
            if (column < row.cells().size() && !row.cells().get(column).isBlank()) data.put(field, row.cells().get(column));
        });
        return data;
    }
}
