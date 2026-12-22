-- V2: shared contacts table + entity subtype tables (class-table inheritance)

CREATE TABLE contacts (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contact_type  VARCHAR(20)  NOT NULL,
    display_name  VARCHAR(255) NOT NULL,
    email         VARCHAR(255),
    phone         VARCHAR(30),
    address_line  VARCHAR(500),
    city          VARCHAR(100),
    state         VARCHAR(100),
    postal_code   VARCHAR(20),
    notes         TEXT,
    custom_fields JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    archived_at   TIMESTAMPTZ,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_by    BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    updated_by    BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_contacts_type   CHECK (contact_type IN ('STUDENT', 'SCHOOL', 'MENTOR', 'CENTRE')),
    CONSTRAINT ck_contacts_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_contacts_archived CHECK ((status = 'ARCHIVED') = (archived_at IS NOT NULL)),
    -- target for the composite FKs of the subtype tables
    CONSTRAINT uq_contacts_id_type UNIQUE (id, contact_type)
);
CREATE INDEX ix_contacts_type_status ON contacts (contact_type, status);
CREATE INDEX ix_contacts_created_at  ON contacts (created_at DESC);
CREATE INDEX ix_contacts_email_lower ON contacts (lower(email));
CREATE INDEX ix_contacts_city_lower  ON contacts (lower(city));
CREATE INDEX trgm_contacts_name  ON contacts USING gin (display_name gin_trgm_ops);
CREATE INDEX trgm_contacts_email ON contacts USING gin (email gin_trgm_ops);
CREATE INDEX trgm_contacts_phone ON contacts USING gin (phone gin_trgm_ops);

-- Hard duplicate guards (soft rules such as name+DOB are checked in the service layer)
CREATE UNIQUE INDEX ux_contacts_mentor_email ON contacts (lower(email))
    WHERE contact_type = 'MENTOR' AND email IS NOT NULL AND status = 'ACTIVE';
CREATE UNIQUE INDEX ux_contacts_student_email ON contacts (lower(email))
    WHERE contact_type = 'STUDENT' AND email IS NOT NULL AND status = 'ACTIVE';
CREATE UNIQUE INDEX ux_contacts_school_name_city ON contacts (lower(display_name), lower(coalesce(city, '')))
    WHERE contact_type = 'SCHOOL' AND status = 'ACTIVE';
CREATE UNIQUE INDEX ux_contacts_centre_name_city ON contacts (lower(display_name), lower(coalesce(city, '')))
    WHERE contact_type = 'CENTRE' AND status = 'ACTIVE';

CREATE TRIGGER trg_contacts_updated BEFORE UPDATE ON contacts
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------- SCHOOLS
CREATE TABLE schools (
    contact_id    BIGINT      PRIMARY KEY,
    contact_type  VARCHAR(20) NOT NULL DEFAULT 'SCHOOL',
    board         VARCHAR(100),
    website       VARCHAR(255),
    CONSTRAINT ck_schools_type CHECK (contact_type = 'SCHOOL'),
    CONSTRAINT fk_schools_contact FOREIGN KEY (contact_id, contact_type)
        REFERENCES contacts (id, contact_type) ON DELETE CASCADE
);

CREATE TABLE school_contact_persons (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT       NOT NULL REFERENCES schools (contact_id) ON DELETE CASCADE,
    name        VARCHAR(150) NOT NULL,
    designation VARCHAR(100),
    email       VARCHAR(255),
    phone       VARCHAR(30),
    is_primary  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_school_contact_persons_school ON school_contact_persons (school_id);
CREATE UNIQUE INDEX ux_school_one_primary_person ON school_contact_persons (school_id) WHERE is_primary;
CREATE TRIGGER trg_scp_updated BEFORE UPDATE ON school_contact_persons
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------- CENTRES
CREATE TABLE centres (
    contact_id    BIGINT      PRIMARY KEY,
    contact_type  VARCHAR(20) NOT NULL DEFAULT 'CENTRE',
    centre_type   VARCHAR(100),
    manager_name  VARCHAR(150),
    CONSTRAINT ck_centres_type CHECK (contact_type = 'CENTRE'),
    CONSTRAINT fk_centres_contact FOREIGN KEY (contact_id, contact_type)
        REFERENCES contacts (id, contact_type) ON DELETE CASCADE
);

-- ---------------------------------------------------------------- MENTORS
CREATE TABLE mentors (
    contact_id       BIGINT      PRIMARY KEY,
    contact_type     VARCHAR(20) NOT NULL DEFAULT 'MENTOR',
    first_name       VARCHAR(100) NOT NULL,
    last_name        VARCHAR(100),
    designation      VARCHAR(100),
    specialisation   VARCHAR(150),
    experience_years NUMERIC(4,1),
    CONSTRAINT ck_mentors_type CHECK (contact_type = 'MENTOR'),
    CONSTRAINT ck_mentors_exp  CHECK (experience_years IS NULL OR experience_years >= 0),
    CONSTRAINT fk_mentors_contact FOREIGN KEY (contact_id, contact_type)
        REFERENCES contacts (id, contact_type) ON DELETE CASCADE
);

-- ---------------------------------------------------------------- STUDENTS
CREATE TABLE students (
    contact_id     BIGINT      PRIMARY KEY,
    contact_type   VARCHAR(20) NOT NULL DEFAULT 'STUDENT',
    first_name     VARCHAR(100) NOT NULL,
    last_name      VARCHAR(100),
    date_of_birth  DATE,
    gender         VARCHAR(20),
    grade_class    VARCHAR(30),
    parent_name    VARCHAR(150),
    parent_email   VARCHAR(255),
    parent_phone   VARCHAR(30),
    school_id      BIGINT      REFERENCES schools (contact_id) ON DELETE RESTRICT,
    CONSTRAINT ck_students_type   CHECK (contact_type = 'STUDENT'),
    CONSTRAINT ck_students_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY')),
    CONSTRAINT ck_students_dob    CHECK (date_of_birth IS NULL OR date_of_birth <= CURRENT_DATE),
    CONSTRAINT fk_students_contact FOREIGN KEY (contact_id, contact_type)
        REFERENCES contacts (id, contact_type) ON DELETE CASCADE
);
CREATE INDEX ix_students_school ON students (school_id);
CREATE INDEX ix_students_grade  ON students (grade_class);
CREATE INDEX ix_students_dob_name ON students (date_of_birth, lower(first_name), lower(last_name));
CREATE INDEX ix_students_parent_email ON students (lower(parent_email));