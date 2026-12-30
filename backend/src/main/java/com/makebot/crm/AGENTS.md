# Makebot CRM - instructions for the coding agent

## About the user
The user is a BEGINNER. Explain every step in very simple language (Marathi/Hinglish is fine).
Give exact file paths and exact commands for Windows Command Prompt (cmd), not Linux.
Never leave incomplete code, missing imports or "TODO" placeholders.
Work ONE phase at a time. Finish, run and verify a phase before starting the next.

## Project
Makebot CRM: contact management + Gmail email communication platform for
Students, Schools, Mentors, Centres (more entity types may be added later).

## Stack
- Backend: Java 21, Spring Boot 3.5.x (see backend/pom.xml), Spring Security, Spring Data JPA/Hibernate,
  PostgreSQL 16, Flyway, springdoc-openapi (Swagger), Apache POI, Gmail API + Google OAuth2, Maven.
- Frontend (later): Angular + TypeScript + Angular Material + SCSS.
- Modular monolith, feature-based packages under com.makebot.crm
  (auth, user, contact, student, school, mentor, centre, communication, emailaccount, emailcampaign,
  emailtemplate, dataimport, dataexport, audit, security, config, common).
- Layers: Controller -> Service -> Repository, DTOs (Java records) for API, global exception handling
  (common/exception/GlobalExceptionHandler returns ApiError JSON), validation, correct HTTP codes.

## Folder layout
makebot-crm/
  docker-compose.yml          (PostgreSQL 16: db makebot_crm, user postgres, password postgres, port 5432)
  docs/er-diagram.md
  backend/pom.xml
  backend/src/main/java/com/makebot/crm/...
  backend/src/main/resources/application.yml
  backend/src/main/resources/db/migration/V1..V5 *.sql   (Flyway)
  frontend/                   (Angular, created in Phase 6)

## Database rules (IMPORTANT)
- Schema is owned by Flyway. NEVER edit V1-V5 migrations. Add new ones as V6__..., V7__...
- Hibernate runs with ddl-auto=validate. Entities must match the schema exactly.
- Class-table inheritance: `contacts` (shared fields) + subtype tables students/schools/mentors/centres,
  where contact_id is both PK and FK, with composite FK (contact_id, contact_type).
- Records are ARCHIVED (status + archived_at), never hard-deleted. audit_logs is append-only
  (users are disabled, never deleted).
- Optimistic locking with a `version` column. Timestamps are timestamptz, stored in UTC.
- email_recipients is the email queue (statuses PENDING, PROCESSING, SENT, FAILED, CANCELLED).
  Claim jobs with SELECT ... FOR UPDATE SKIP LOCKED. UNIQUE(campaign_id, lower(to_email)) prevents duplicates.
  Each recipient has its own Message-ID header; before retrying a stuck PROCESSING job, check Gmail for it.
- Gmail: scope gmail.send (+ openid email) only. Refresh tokens encrypted with AES-256-GCM, key from
  environment variable, never committed, never logged. Never store Gmail passwords.

## Business decisions already made
- Student email is optional. A campaign chooses recipient target PRIMARY, PARENT or BOTH.
- Parent details are 3 fields on the student. A student can have many centres, at most one primary.
- School contact persons live in school_contact_persons. Centre manager is free text.
- One campaign targets one entity type. Drafts are stored in the app (campaign status DRAFT).
- Roles: ADMIN (everything), STAFF (add/edit/search/import/export/send email), VIEWER (read-only).
- No bounce/reply tracking. Unsubscribe link + suppression list (email_preferences) are required.

## Known local issue
Windows reports timezone Asia/Calcutta and PostgreSQL rejects it.
MakebotCrmApplication.main must call TimeZone.setDefault(TimeZone.getTimeZone("UTC")) before SpringApplication.run.

## Roadmap
1 Architecture (done) | 2 DB schema (done) | 3 Backend setup (finishing) | 4 Auth + security |
5 Entity CRUD APIs | 6 Angular setup + layout | 7 Dynamic forms + directory | 8 Profile pages |
9 Gmail OAuth + send-one-email spike | 10 Excel import/export | 11 Composer + templates |
12 Bulk campaigns + queue worker | 13 Tests, Docker deployment.

## How to answer after every phase
1) What was built, 2) files created/changed with full paths, 3) commands to run (Windows cmd),
4) how to test it (URLs / expected output), 5) what the next phase is.
Run `mvn -q -DskipTests compile` (and tests) yourself and fix errors before reporting success.

- Phase 5A DONE and verified in Swagger: schools and centres (create, duplicate 409, list/search/filter, edit with version, archive/restore, permissions).
- Local PostgreSQL runs on host port 5433 (docker-compose maps 5433:5432). Run the app with SPRING_DATASOURCE_URL/USERNAME/PASSWORD.
- Maven: C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd. Always run "mvn clean test" before saying a task is done.
- LESSONS: every injected class needs a Spring stereotype (@Service/@Component/@RestController); every feature needs at least one
  full-context integration test (Testcontainers + MockMvc) so startup bugs are caught by tests, not by me; unexpected exceptions
  must be logged with a stack trace; all errors use the same ApiError JSON; Swagger pre-fills junk ("string", ["string"]) so
  invalid input (bad sort, bad enum) must return 400, never 500.
- NEXT: cleanup prompt (sort validation, uniform error JSON), then Phase 5B Mentors, 5C Students, 5D directory/search/lookups.

## Phase 6: run the app locally (Windows cmd)
Start Docker Desktop. In the first cmd window, keep your existing JWT_SECRET and admin environment settings.
```cmd
cd /d C:\makebot-crm
docker compose up -d
cd backend
set SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/makebot_crm
set SPRING_DATASOURCE_USERNAME=postgres
C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd spring-boot:run
```
In a second cmd window:
```cmd
cd /d C:\makebot-crm\frontend
set NODE_USE_SYSTEM_CA=1
npm install
npm start
```
Open http://localhost:4200. Angular forwards /api requests to port 8080.

## Working rules (apply to EVERY task)
- I am a beginner. Explain simply and give exact Windows cmd commands.
- NEVER modify Flyway migrations V1-V5. New migrations only as V6, V7... and only when truly needed.
- NEVER delete or reset PostgreSQL data, Docker volumes, or run "docker compose down -v". Never commit; I commit.
- Do not guess API field names: read /v3/api-docs or the source. If something is missing in the backend or frontend, STOP and tell me exactly what.
- Secrets come from environment variables only. Never log tokens, passwords, OAuth codes or full email bodies. Never commit secrets.
- All errors use {timestamp,status,code,message,path,fieldErrors:[{field,message}]}. Invalid input is 400, never 500.
- Every feature needs automated tests (MockMvc + Testcontainers for backend, unit tests for frontend).
- Do not claim completion unless "C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd clean test" and "npm run build" and
  "npm test -- --watch=false" pass. Paste the final result lines. Say clearly what you could not run.
- Final report: files changed, endpoints used, test results, manual test script with realistic data (no "string" placeholders), what comes next.
