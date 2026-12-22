package com.makebot.crm.system;

import java.util.Map;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {
    private final JdbcTemplate jdbcTemplate;
    private final Flyway flyway;

    public SystemController(JdbcTemplate jdbcTemplate, Flyway flyway) {
        this.jdbcTemplate = jdbcTemplate;
        this.flyway = flyway;
    }

    @GetMapping("/ping")
    public Map<String, Object> ping() {
        Integer tables = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                """, Integer.class);
        var applied = flyway.info().applied();
        String latest = applied.length == 0 ? null : applied[applied.length - 1].getVersion().getVersion();
        return Map.of("status", "UP", "publicTables", tables == null ? 0 : tables,
                "latestMigration", latest == null ? "0" : latest);
    }
}
