-- V4: Gmail accounts, templates, campaigns, queue, attachments, preferences

CREATE TABLE email_accounts (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider                VARCHAR(20)  NOT NULL DEFAULT 'GMAIL',
    email_address           VARCHAR(255) NOT NULL,
    display_name            VARCHAR(150),
    refresh_token_enc       TEXT,                 -- AES-256-GCM, base64(iv||ciphertext||tag)
    access_token_enc        TEXT,
    access_token_expires_at TIMESTAMPTZ,
    scopes                  TEXT,
    status                  VARCHAR(20)  NOT NULL DEFAULT 'CONNECTED',
    last_error              TEXT,
    daily_send_limit        INTEGER      NOT NULL DEFAULT 400,
    per_minute_limit        INTEGER      NOT NULL DEFAULT 20,
    connected_by            BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    connected_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    disconnected_at         TIMESTAMPTZ,
    version                 BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_email_accounts_provider CHECK (provider IN ('GMAIL')),
    CONSTRAINT ck_email_accounts_status   CHECK (status IN ('CONNECTED', 'REVOKED', 'ERROR')),
    CONSTRAINT ck_email_accounts_limits   CHECK (daily_send_limit > 0 AND per_minute_limit > 0)
);
CREATE UNIQUE INDEX ux_email_accounts_address ON email_accounts (lower(email_address));

CREATE TABLE email_signatures (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT      REFERENCES users (id) ON DELETE CASCADE,   -- NULL = organisation-wide
    name        VARCHAR(100) NOT NULL,
    body_html   TEXT         NOT NULL,
    is_default  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_email_signatures_user ON email_signatures (user_id);
CREATE TRIGGER trg_email_signatures_updated BEFORE UPDATE ON email_signatures
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE email_templates (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(200) NOT NULL,
    entity_type  VARCHAR(20),                      -- NULL = usable for any entity
    subject      VARCHAR(500) NOT NULL,
    body_html    TEXT         NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    archived_at  TIMESTAMPTZ,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_by   BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_email_templates_type   CHECK (entity_type IS NULL OR entity_type IN ('STUDENT', 'SCHOOL', 'MENTOR', 'CENTRE')),
    CONSTRAINT ck_email_templates_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);
CREATE UNIQUE INDEX ux_email_templates_name ON email_templates (lower(name)) WHERE status = 'ACTIVE';
CREATE TRIGGER trg_email_templates_updated BEFORE UPDATE ON email_templates
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE email_campaigns (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                  VARCHAR(200) NOT NULL,
    email_account_id      BIGINT       NOT NULL REFERENCES email_accounts (id) ON DELETE RESTRICT,
    template_id           BIGINT       REFERENCES email_templates (id) ON DELETE SET NULL,
    recipient_entity_type VARCHAR(20),             -- NULL for ad-hoc composer mail
    recipient_email_target VARCHAR(10) NOT NULL DEFAULT 'PRIMARY',
    subject_template      VARCHAR(500) NOT NULL,
    body_template_html    TEXT         NOT NULL,
    body_template_text    TEXT,
    cc_addresses          TEXT,
    bcc_addresses         TEXT,
    signature_html        TEXT,
    status                VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    is_test               BOOLEAN      NOT NULL DEFAULT FALSE,
    idempotency_key       VARCHAR(100),
    scheduled_at          TIMESTAMPTZ,
    queued_at             TIMESTAMPTZ,
    started_at            TIMESTAMPTZ,
    completed_at          TIMESTAMPTZ,
    cancelled_at          TIMESTAMPTZ,
    total_count           INTEGER      NOT NULL DEFAULT 0,
    sent_count            INTEGER      NOT NULL DEFAULT 0,
    failed_count          INTEGER      NOT NULL DEFAULT 0,
    cancelled_count       INTEGER      NOT NULL DEFAULT 0,
    version               BIGINT       NOT NULL DEFAULT 0,
    created_by            BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_campaigns_status CHECK (status IN
        ('DRAFT', 'QUEUED', 'RUNNING', 'PAUSED', 'COMPLETED', 'CANCELLED', 'FAILED')),
    CONSTRAINT ck_campaigns_type   CHECK (recipient_entity_type IS NULL OR recipient_entity_type IN ('STUDENT', 'SCHOOL', 'MENTOR', 'CENTRE')),
    CONSTRAINT ck_campaigns_target CHECK (recipient_email_target IN ('PRIMARY', 'PARENT', 'BOTH')),
    CONSTRAINT ck_campaigns_counts CHECK (sent_count + failed_count + cancelled_count <= total_count)
);
CREATE UNIQUE INDEX ux_campaigns_idempotency ON email_campaigns (created_by, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX ix_campaigns_status  ON email_campaigns (status);
CREATE INDEX ix_campaigns_created ON email_campaigns (created_at DESC);
CREATE TRIGGER trg_campaigns_updated BEFORE UPDATE ON email_campaigns
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- One row per email to send. This table IS the queue.
CREATE TABLE email_recipients (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    campaign_id         BIGINT       NOT NULL REFERENCES email_campaigns (id) ON DELETE CASCADE,
    contact_id          BIGINT       REFERENCES contacts (id) ON DELETE SET NULL,
    to_email            VARCHAR(255) NOT NULL,
    to_name             VARCHAR(255),
    rendered_subject    VARCHAR(998),
    rendered_body_html  TEXT,
    rendered_body_text  TEXT,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts            INTEGER      NOT NULL DEFAULT 0,
    max_attempts        INTEGER      NOT NULL DEFAULT 3,
    next_attempt_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    locked_at           TIMESTAMPTZ,
    locked_by           VARCHAR(100),
    message_id_header   VARCHAR(255) NOT NULL,     -- our own RFC 5322 Message-ID, used for duplicate checks
    gmail_message_id    VARCHAR(64),
    gmail_thread_id     VARCHAR(64),
    sent_at             TIMESTAMPTZ,
    error_code          VARCHAR(50),
    last_error          TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_recipients_status CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_recipients_attempts CHECK (attempts >= 0 AND max_attempts > 0),
    CONSTRAINT ck_recipients_sent CHECK ((status = 'SENT') = (sent_at IS NOT NULL)),
    CONSTRAINT ck_recipients_lock CHECK (status <> 'PROCESSING' OR locked_at IS NOT NULL)
);
-- duplicate-send prevention: same address cannot be queued twice in one campaign
CREATE UNIQUE INDEX ux_recipients_campaign_email ON email_recipients (campaign_id, lower(to_email));
CREATE UNIQUE INDEX ux_recipients_message_id ON email_recipients (message_id_header);
-- worker claim query
CREATE INDEX ix_recipients_queue ON email_recipients (next_attempt_at, id)
    WHERE status = 'PENDING';
CREATE INDEX ix_recipients_processing ON email_recipients (locked_at)
    WHERE status = 'PROCESSING';
CREATE INDEX ix_recipients_campaign_status ON email_recipients (campaign_id, status);
CREATE INDEX ix_recipients_contact ON email_recipients (contact_id, created_at DESC);
CREATE INDEX ix_recipients_email_lower ON email_recipients (lower(to_email));
CREATE TRIGGER trg_recipients_updated BEFORE UPDATE ON email_recipients
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE email_attachments (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    campaign_id  BIGINT       REFERENCES email_campaigns (id) ON DELETE CASCADE,
    template_id  BIGINT       REFERENCES email_templates (id) ON DELETE CASCADE,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    storage_key  VARCHAR(500) NOT NULL,
    sha256       VARCHAR(64),
    uploaded_by  BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- 0 parents = freshly uploaded and not yet attached; never both
    CONSTRAINT ck_attachments_parent CHECK (num_nonnulls(campaign_id, template_id) <= 1),
    CONSTRAINT ck_attachments_size   CHECK (size_bytes > 0)
);
CREATE INDEX ix_attachments_campaign ON email_attachments (campaign_id);
CREATE INDEX ix_attachments_template ON email_attachments (template_id);
CREATE UNIQUE INDEX ux_attachments_storage_key ON email_attachments (storage_key);

-- Suppression list: always checked when queueing AND just before sending
CREATE TABLE email_preferences (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contact_id   BIGINT       REFERENCES contacts (id) ON DELETE SET NULL,
    email        VARCHAR(255) NOT NULL,
    opted_out    BOOLEAN      NOT NULL DEFAULT TRUE,
    source       VARCHAR(30)  NOT NULL,
    reason       VARCHAR(500),
    opted_out_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_email_prefs_source CHECK (source IN ('UNSUBSCRIBE_LINK', 'MANUAL', 'BOUNCE', 'IMPORT'))
);
CREATE UNIQUE INDEX ux_email_prefs_email ON email_preferences (lower(email));
CREATE INDEX ix_email_prefs_contact ON email_preferences (contact_id);
CREATE TRIGGER trg_email_prefs_updated BEFORE UPDATE ON email_preferences
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();