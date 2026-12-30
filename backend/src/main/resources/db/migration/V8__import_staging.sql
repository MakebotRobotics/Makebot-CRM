CREATE TABLE import_jobs (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users(id),
    entity_type varchar(20) NOT NULL CHECK (entity_type IN ('students','mentors','schools','centres','franchisees')),
    status varchar(12) NOT NULL DEFAULT 'UPLOADED'
        CHECK (status IN ('UPLOADED','MAPPED','VALIDATED','QUEUED','RUNNING','COMPLETE','FAILED')),
    headers jsonb NOT NULL DEFAULT '[]',
    mapping jsonb NOT NULL DEFAULT '{}',
    create_missing boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    finished_at timestamptz
);
CREATE INDEX ix_import_jobs_work ON import_jobs(id) WHERE status IN ('QUEUED','RUNNING');

CREATE TABLE import_rows (
    job_id bigint NOT NULL REFERENCES import_jobs(id) ON DELETE CASCADE,
    row_number integer NOT NULL CHECK (row_number >= 2),
    cells jsonb NOT NULL,
    status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','VALID','WARNING','ERROR','DUPLICATE','CREATED')),
    messages jsonb NOT NULL DEFAULT '[]',
    PRIMARY KEY (job_id, row_number)
);
CREATE INDEX ix_import_rows_status ON import_rows(job_id, status, row_number);
