package com.makebot.crm.emailaccount;

import com.makebot.crm.common.exception.ResourceNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class EmailAccountRepository {
    public record View(long id, String emailAddress, String status, Instant connectedAt, String lastError) {}

    record Locked(long id, String email, String status, String refresh, String access, Instant expiresAt) {
        @Override public String toString() { return "Email account #" + id; }
    }

    private final JdbcTemplate db;

    EmailAccountRepository(JdbcTemplate db) { this.db = db; }

    List<View> list() {
        return db.query("""
                select id, email_address, status, connected_at, last_error
                from email_accounts where provider='GMAIL' order by lower(email_address)
                """, (rs, i) -> new View(rs.getLong("id"), rs.getString("email_address"),
                        rs.getString("status"), instant(rs, "connected_at"), rs.getString("last_error")));
    }

    Locked lock(long id) {
        return db.query("""
                select id, email_address, status, refresh_token_enc, access_token_enc, access_token_expires_at
                from email_accounts where id=? and provider='GMAIL' for update
                """, (rs, i) -> new Locked(rs.getLong("id"), rs.getString("email_address"),
                        rs.getString("status"), rs.getString("refresh_token_enc"),
                        rs.getString("access_token_enc"), instant(rs, "access_token_expires_at")), id)
                .stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Email account not found"));
    }

    long connect(String email, String name, String refresh, String access, Instant expiresAt, String scopes, long actorId) {
        return db.queryForObject("""
                insert into email_accounts (provider,email_address,display_name,refresh_token_enc,access_token_enc,
                    access_token_expires_at,scopes,status,connected_by)
                values ('GMAIL',?,?,?,?,?,?,'CONNECTED',?)
                on conflict (lower(email_address)) do update set
                    display_name=excluded.display_name, refresh_token_enc=excluded.refresh_token_enc,
                    access_token_enc=excluded.access_token_enc, access_token_expires_at=excluded.access_token_expires_at,
                    scopes=excluded.scopes, status='CONNECTED', connected_by=excluded.connected_by,
                    connected_at=now(), disconnected_at=null, last_error=null, version=email_accounts.version+1
                returning id
                """, Long.class, email, name, refresh, access, Timestamp.from(expiresAt), scopes, actorId);
    }

    void refreshed(long id, String refresh, String access, Instant expiresAt) {
        db.update("""
                update email_accounts set refresh_token_enc=coalesce(?,refresh_token_enc),
                    access_token_enc=?, access_token_expires_at=?, last_error=null, version=version+1
                where id=?
                """, refresh, access, Timestamp.from(expiresAt), id);
    }

    void requireReconnect(long id) {
        db.update("""
                update email_accounts set status='ERROR', last_error='Reconnect Gmail',
                    access_token_enc=null, access_token_expires_at=null, version=version+1 where id=?
                """, id);
    }

    void revoke(long id) {
        db.update("""
                update email_accounts set status='REVOKED', last_error=null, refresh_token_enc=null,
                    access_token_enc=null, access_token_expires_at=null, disconnected_at=now(), version=version+1
                where id=?
                """, id);
    }

    private static Instant instant(ResultSet rs, String field) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(field);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
