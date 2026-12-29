CREATE TABLE tags (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(100) NOT NULL CHECK(btrim(name)<>'')
);
CREATE UNIQUE INDEX ux_tag_name ON tags(lower(name));
CREATE TABLE contact_tags (
    contact_id bigint REFERENCES contacts(id),
    tag_id bigint REFERENCES tags(id),
    PRIMARY KEY(contact_id,tag_id)
);
CREATE INDEX ix_tag_contacts ON contact_tags(tag_id);
CREATE TABLE contact_activities (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contact_id bigint NOT NULL REFERENCES contacts(id),
    activity_type varchar(20) NOT NULL CHECK(activity_type IN ('NOTE','CALL_LOG','MEETING','STATUS_CHANGE')),
    summary varchar(255) NOT NULL, details varchar(4000),
    occurred_at timestamptz NOT NULL DEFAULT now(),
    created_by bigint NOT NULL REFERENCES users(id),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_activity_timeline ON contact_activities(contact_id,occurred_at DESC);
CREATE FUNCTION reject_activity_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Activities are append-only';
END $$;
CREATE TRIGGER trg_activity_immutable BEFORE UPDATE OR DELETE ON contact_activities
    FOR EACH STATEMENT EXECUTE FUNCTION reject_activity_change();
CREATE TABLE crm_tasks (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contact_id bigint REFERENCES contacts(id), assigned_to bigint NOT NULL REFERENCES users(id),
    title varchar(200) NOT NULL, description varchar(1000), due_date date NOT NULL,
    priority varchar(10) NOT NULL DEFAULT 'MEDIUM' CHECK(priority IN ('LOW','MEDIUM','HIGH')),
    status varchar(12) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','COMPLETED','CANCELLED')),
    completed_at timestamptz, created_by bigint NOT NULL REFERENCES users(id),
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK ((status='COMPLETED')=(completed_at IS NOT NULL))
);
CREATE INDEX ix_task_owner_due ON crm_tasks(assigned_to,status,due_date);
CREATE INDEX ix_task_contact ON crm_tasks(contact_id,status);
CREATE TRIGGER trg_task_updated BEFORE UPDATE ON crm_tasks FOR EACH ROW EXECUTE FUNCTION set_updated_at();
