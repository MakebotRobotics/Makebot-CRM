-- V3: many-to-many relationships between entities

CREATE TABLE student_centres (
    student_id  BIGINT      NOT NULL REFERENCES students (contact_id) ON DELETE CASCADE,
    centre_id   BIGINT      NOT NULL REFERENCES centres  (contact_id) ON DELETE RESTRICT,
    is_primary  BOOLEAN     NOT NULL DEFAULT FALSE,
    joined_on   DATE,
    left_on     DATE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (student_id, centre_id),
    CONSTRAINT ck_student_centres_dates CHECK (left_on IS NULL OR joined_on IS NULL OR left_on >= joined_on)
);
CREATE INDEX ix_student_centres_centre ON student_centres (centre_id);
CREATE UNIQUE INDEX ux_student_one_primary_centre ON student_centres (student_id) WHERE is_primary;

CREATE TABLE mentor_schools (
    mentor_id   BIGINT      NOT NULL REFERENCES mentors (contact_id) ON DELETE CASCADE,
    school_id   BIGINT      NOT NULL REFERENCES schools (contact_id) ON DELETE RESTRICT,
    role        VARCHAR(100),
    since       DATE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (mentor_id, school_id)
);
CREATE INDEX ix_mentor_schools_school ON mentor_schools (school_id);

CREATE TABLE mentor_centres (
    mentor_id   BIGINT      NOT NULL REFERENCES mentors (contact_id) ON DELETE CASCADE,
    centre_id   BIGINT      NOT NULL REFERENCES centres (contact_id) ON DELETE RESTRICT,
    role        VARCHAR(100),
    since       DATE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (mentor_id, centre_id)
);
CREATE INDEX ix_mentor_centres_centre ON mentor_centres (centre_id);