ALTER TABLE contacts DROP CONSTRAINT ck_contacts_type,
    ADD CONSTRAINT ck_contacts_type CHECK (contact_type IN ('STUDENT','SCHOOL','MENTOR','CENTRE','FRANCHISEE')),
    ADD stage varchar(30) NOT NULL DEFAULT 'ACTIVE_CLIENT'
        CHECK (stage IN ('ACTIVE_CLIENT','NEW_INQUIRY','CONTACTED','DEMO_SCHEDULED','PROPOSAL_SENT','ENROLLED_PARTNERED','LOST_DROPPED')),
    ADD lost_reason varchar(255),
    ADD lead_source varchar(30) CHECK (lead_source IN ('WEBSITE','REFERRAL','SCHOOL_EVENT','WALK_IN','PARTNER','OTHER')),
    ADD priority varchar(10) CHECK (priority IN ('LOW','MEDIUM','HIGH')),
    ADD assigned_to_user_id bigint REFERENCES users(id);
ALTER TABLE contacts ALTER stage SET DEFAULT 'NEW_INQUIRY';
CREATE INDEX ix_contacts_owner ON contacts(assigned_to_user_id);
CREATE INDEX ix_contacts_stage ON contacts(stage,status);
CREATE INDEX ix_contacts_state ON contacts(lower(state));
CREATE INDEX ix_contacts_updated ON contacts(updated_at DESC);
CREATE UNIQUE INDEX ux_franchise_name_city ON contacts(lower(display_name),lower(coalesce(city,'')))
    WHERE contact_type='FRANCHISEE' AND status='ACTIVE';

CREATE TABLE franchisees (
    contact_id bigint PRIMARY KEY,
    contact_type varchar(20) NOT NULL DEFAULT 'FRANCHISEE' CHECK(contact_type='FRANCHISEE'),
    FOREIGN KEY(contact_id,contact_type) REFERENCES contacts(id,contact_type) ON DELETE CASCADE,
    legal_entity_name varchar(255), owner_name varchar(150), franchise_code varchar(50),
    territory varchar(150), gstin varchar(15), pan varchar(10), onboarding_date date,
    agreement_start_date date, agreement_end_date date,
    franchise_tier varchar(20) CHECK(franchise_tier IN ('STANDARD','MASTER','FOFO','FOCO')),
    CHECK(agreement_end_date >= agreement_start_date),
    active boolean NOT NULL DEFAULT true
);
-- Keep the partial unique index in sync even on concurrent restore/create.
CREATE FUNCTION sync_franchise_status() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE franchisees SET active=(NEW.status='ACTIVE') WHERE contact_id=NEW.id;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_franchise_status AFTER UPDATE OF status ON contacts
    FOR EACH ROW WHEN (NEW.contact_type='FRANCHISEE' AND NEW.status<>OLD.status)
    EXECUTE FUNCTION sync_franchise_status();
CREATE UNIQUE INDEX ux_franchise_code ON franchisees(lower(franchise_code)) WHERE active;
CREATE INDEX ix_franchise_tier ON franchisees(franchise_tier);
CREATE INDEX ix_franchise_territory ON franchisees(lower(territory));
CREATE INDEX ix_franchise_agreement ON franchisees(agreement_end_date);
ALTER TABLE centres ADD franchisee_id bigint REFERENCES franchisees(contact_id);
CREATE INDEX ix_centre_franchisee ON centres(franchisee_id);
