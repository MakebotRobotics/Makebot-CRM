-- V5: append-only audit trail

CREATE TABLE audit_logs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT      REFERENCES users (id),   -- users are disabled, never deleted
    user_email   VARCHAR(255),                    -- snapshot, survives user removal
    action       VARCHAR(50) NOT NULL,            -- CREATE, UPDATE, ARCHIVE, RESTORE, LOGIN, SEND_CAMPAIGN, ...
    entity_type  VARCHAR(50) NOT NULL,
    entity_id    BIGINT,
    old_values   JSONB,
    new_values   JSONB,
    ip_address   VARCHAR(45),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_entity  ON audit_logs (entity_type, entity_id);
CREATE INDEX ix_audit_user    ON audit_logs (user_id);
CREATE INDEX ix_audit_created ON audit_logs (created_at DESC);

-- Make the table append-only at the database level.
CREATE OR REPLACE FUNCTION audit_logs_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_no_update BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_immutable();