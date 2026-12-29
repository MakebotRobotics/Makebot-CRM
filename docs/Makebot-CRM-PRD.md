# Makebot CRM — Product Requirements Document

**Baseline:** 29 December 2026 · Phases 1–7c · Local development
**Audience:** product owner, administrators, operations staff, developers and testers
**Purpose:** document what the current product must do, how to accept it, and where the next phase begins. This is not a production release certificate.

## 1. Product and scope

Makebot CRM gives an education team one place to find and maintain students, schools, mentors and learning centres. The core task is to find the right person or organisation, check whether it already exists, save accurate details and relationships, and make corrections without losing someone else's work. Email communication is a future use of this directory, not a current sending capability.

**Example journey:** A staff member checks for a school in Mumbai, creates it if missing, adds a student, assigns the student to that school and two centres, chooses the primary centre, then finds the student using the school filter. An administrator can later archive the school without erasing the student or the history.

### Outcomes and acceptance measures

| Outcome | How to verify |
|---|---|
| One trustworthy directory | The same filters produce the same list total and matching-ID count before exclusions, within the selection limit. |
| Fewer accidental duplicates | Active hard duplicates are rejected; similar student names alone never prevent enrolment. |
| Safe changes | A stale save cannot overwrite a newer version. Unrelated edits preserve custom fields. Archiving retains the record. |
| Appropriate access | Viewers cannot write contacts, staff cannot archive, and only admins manage accounts. Direct API calls enforce permissions too. |
| Reliable recovery | A failed relationship save is distinguishable from a failed record save; users can correct it without creating another contact. |

These are acceptance criteria, not measured usage statistics. Production adoption, uptime and latency targets have not been agreed.

## 2. Delivery map

“UI + API” means both the Angular screen and supporting server operations exist. “API only” requires an API client such as Swagger. “Placeholder” means navigation or storage exists, not the business workflow.

| Phase | Delivered scope | Boundary |
|---|---|---|
| 1 — Architecture | Feature-based Spring Boot application, separate Angular client and PostgreSQL | One backend application, not separate services |
| 2 — Database | Flyway V1–V5, shared contacts, subtype tables, links, users, audit and email storage | Database structure alone does not enable email |
| 3 — Backend foundation | UTC startup, database validation, ping, health, Swagger, shared errors | Local diagnostics, not production monitoring |
| 4 — Identity | Login, session renewal, logout, roles and user administration | Account management API only |
| 5a — Organisations | School and centre lifecycle, duplicate checks, school contact people | Contact people API only |
| 5b — Mentors | Mentor lifecycle, school and centre relationships, reverse lists | Link role and start date available via API |
| 5c — Students | Student lifecycle, parent details, school, centre membership and duplicate warnings | Parent is not a separate account |
| 5d — Read APIs | Lookups, grouped search, matching IDs and dashboard | Email statistics are placeholders |
| 6 — Angular foundation | Login, protected shell, navigation, dashboard, shared components, development proxy | Several navigation destinations remain placeholders |
| 7a — Initial forms | School and student entry, school lookup and inline school creation | UI + API |
| 7b — Directory | Four tabs, URL state, filters, search, pagination, selection, admin actions | Bulk export and send disabled; profiles are previews |
| 7c — Record maintenance | Mentor and centre entry, student centres, all four editors, link changes, conflict recovery and role controls | Automated frontend checks use simulated API responses; live end-to-end acceptance remains separate |

Cross-phase fixes include correct 401/403 responses, uniform errors, validation of sort fields, distinct OpenAPI request schemas, board and centre-type filter parity, and preservation of omitted custom fields.

## 3. People and permissions

A **user** signs in to operate the CRM. A **contact** is a student, school, mentor or centre being managed. Creating a contact does not create a login.

| Capability | ADMIN | STAFF | VIEWER |
|---|:---:|:---:|:---:|
| Dashboard, directory, contact reads, lookups, quick search | Yes | Yes | Yes |
| Select matching IDs (read-only operation) | Yes | Yes | Yes |
| Add, edit, check duplicates, change relationships | Yes | Yes | No |
| Maintain school contact people through API | Yes | Yes | No |
| Archived filter in Directory, archive and restore actions | Yes | No | No |
| Manage users through API | Yes | No | No |
| Send campaigns or export spreadsheets today | No | No | No |

The archived filter is a screen restriction; it is not a claim that the API hides all archived data from other authenticated roles. Hiding a menu item never replaces server authorization.

### Identity and session requirements

- **AUTH-01:** No public registration. On initial startup, create the first administrator from environment settings only when there are no users. Administrators create subsequent accounts, edit names/emails, change roles, enable/disable accounts and reset passwords. Account creation and reset require at least eight password characters. Disable rather than delete users.
- **AUTH-02:** Login accepts email and password. Return an access token and user ID, email, full name, role and enabled state. Hash passwords with BCrypt. Never return password hashes.
- **AUTH-03:** Default access lifetime is 15 minutes. Keep the access token only in browser memory. Use a rotating HttpOnly, SameSite=Lax refresh cookie scoped to /api/v1/auth with a 30-day maximum age. Store only a SHA-256 hash of the refresh token on the server.
- **AUTH-04:** On reload, try refresh before deciding whether to show login. Send credentials and the Bearer token through the existing HTTP interceptor. For a protected request returning 401, refresh once and retry once. If renewal fails, clear the session and return to login without looping. A 403 is a permission denial, not a request to refresh.
- **AUTH-05:** Logout ends the refresh session and clears browser authentication state. Login, refresh, Swagger/OpenAPI, health, ping and browser preflight requests are public exceptions. Protect business endpoints.
- **AUTH-06:** Local HTTP currently uses a non-Secure refresh cookie. HTTPS, Secure cookies and a review of public diagnostics are release prerequisites, not completed production controls.

## 4. Screens and user journeys

| Route | Expected behaviour |
|---|---|
| /login | Email and password validation, visibility toggle, busy state, friendly failure message |
| /dashboard | Four active totals, recent records, email placeholders, quick actions, loading and error states |
| /add | ADMIN/STAFF select School, Student, Mentor or Centre; all four cards enabled when idle |
| /directory | Redirect to /directory/students |
| /directory/:type | Filtered, paged directory for students, schools, mentors or centres |
| /records/:type/:id/edit | ADMIN/STAFF load a saved contact; archived records are read-only |
| /profile/:type/:id | Name and ID preview only; full profile deferred |
| Unknown route | Dashboard, subject to sign-in |

The responsive shell uses a dark navy sidebar, light workspace, rounded cards and a top bar with page title, notification icon and user menu. The notification icon does not establish a working notification service. Communication, Email Campaigns, Email Templates and Email History are placeholders. Import/Export is visible to staff and admins; Settings is admin-only. Neither is a complete management screen.

**DASH-01:** The summary returns active and archived counts separately for all four types, the ten most recently created contacts across types and email statistics. Recent means created, not edited; the recent query is not restricted to active contacts. The dashboard shows active cards. Campaigns, sent and failed are currently zero placeholders, not delivery measurements.

## 5. Contact requirements and data dictionary

All contacts have a stable ID, type, server-generated display name, status, version, timestamps, creator/updater references and shared custom-field storage. An organisation displays its name; a person displays first and last names without requiring a surname. The browser must not supply the authoritative display name.

**Shared validation:** Trim text; reject whitespace-only required names. Email addresses must be valid when supplied. Usual maximums: email 255, phone 30, city/state 100, address 500 and notes 2,000 characters. PIN codes are six digits when supplied and are text, not arithmetic values. Fields below are optional unless marked **required**.

### ORG-01 — Schools

- **name** required, maximum 255; board 100; email, phone, address, city, state, pinCode, website 255 and notes. The form validates a full HTTP or HTTPS website address.
- An active school with the same name and city, ignoring case, is a hard duplicate. Check before creation and on changes that can introduce a collision.
- School contact people have required name (150), designation (100), email, phone and primary flag. At most one primary person per school. Adding, editing and removing these people is separate from editing the school.
- Archiving a school with active students or mentors is permitted. The API returns the combined count in warningActiveStudentsOrMentors. This is not automatic reassignment or cascading archive.

### ORG-02 — Centres

- **name** required, maximum 255; centreType 100, email, phone, address, city, state, pinCode, managerName 150 and notes.
- The manager is free text, not a user or mentor relationship. Active duplicate rule: same name and city ignoring case, within centres only.

### PERSON-01 — Mentors

- **firstName** required (100), lastName (100), **email** required, phone, designation (100), specialisation (150), experienceYears (zero or higher), city and notes.
- Active mentor email must be unique ignoring case. A mentor can have multiple schools and centres. Create accepts schoolIds and centreIds; edit changes individual links. Existing unchanged links must not be rewritten, because they may carry optional role and since information not edited on this screen.
- Repeating a link must not create a second membership. A new link to an archived organisation must fail with a clear business-rule message.

### PERSON-02 — Students

- **firstName** required (100), lastName (100), optional email, phone, dateOfBirth (not in the future), gender, gradeClass (30), parentName (150), parentEmail, parentPhone, schoolId, address, city, state and notes.
- Gender may be empty or MALE, FEMALE, OTHER, PREFER_NOT_TO_SAY. Parent details belong to the student. A missing student email must not prevent creation.
- A student has zero or one school. Assign an existing active school through schoolId. An unavailable or archived school is not a valid assignment. The form can create a school in a dialog and select it without losing student details.
- A student can have many centres and at most one primary. Choosing another primary unsets the previous one. Each membership carries centreId, primary, optional joinedOn and leftOn. The UI edits the joining date and preserves an existing leaving date. A leaving date cannot precede joining.
- A matching active email is a hard duplicate. Matching first name, last name and birth date is a soft match: report it through duplicate checking and creation warnings, but allow creation. The live form hint focuses on email; it is not a full soft-match review screen.

## 6. Create, edit and recovery rules

1. **FORM-01 — Entry:** Reuse the same form per type for creation and editing. Validate locally, show messages under fields and disable Save while invalid or saving. Prevent duplicate submissions. A successful create returns 201 and Location, clears the form and provides a View action.
2. **FORM-02 — Lookup:** Wait 300 ms after typing and cancel obsolete requests. Show name and city, loading, empty and clear states. Use active results only. Multi-select must not add the same ID twice.
3. **FORM-03 — Duplicates:** After required inputs are valid, debounce checks using name and city for organisations or email and required first name for people. Ignore the current record during editing. A hint is advisory and opens an existing-record preview. The server and unique indexes remain authoritative even if a check fails or two users save simultaneously.
4. **FORM-04 — Editing:** Load by ID, populate fields and links, submit the loaded version and retain the returned version after success. A second save must work without reopening. Omitted customFields must not clear previously stored values. These screens do not implement a custom-field editor.
5. **FORM-05 — Conflict:** On 409 CONCURRENT_MODIFICATION show “Someone else changed this record. Reload to see the latest.” Stop further saves until reload. Reload discards stale local changes and fetches the latest values and relationships. Do not automatically overwrite the newer record.
6. **FORM-06 — Relationships:** Create with initial relationships. On edit save the main record first, then send only changed links, one at a time. If a link fails, disclose that the main record was saved, show the reason and preserve pending work. Do not report full success or repeat completed link operations on retry. This sequence is not one database transaction across HTTP requests.
7. **FORM-07 — Leaving:** Warn before navigating away from a dirty edit. Cancelling keeps work intact. A saved clean form should not prompt. This applies to in-app edit navigation, not guaranteed recovery from closing the browser.
8. **FORM-08 — Lifecycle:** Admin confirms Archive or Restore. Refresh state after success. Archived records show “This record is archived” and cannot be edited in the form. A missing record displays “Record not found”. No permanent contact deletion.

## 7. Directory and search

**DIR-01 — Browse.** Tabs are Students, Schools, Mentors and Centres. Preserve type, q, filters, page, size and sort in the URL so refresh and Back restore the view. Default to ACTIVE. Show removable chips and Clear all. Do not persist contacts or selections in local storage.

| Tab | Filters in addition to q and status | Context shown beside name, email, phone, city and status |
|---|---|---|
| Students | schoolId, centreId, city, grade, gender | School and centres |
| Schools | city, state, board | Board |
| Mentors | city, specialisation, schoolId, centreId | Specialisation |
| Centres | city, state, centreType | Centre type |

The student form field is gradeClass; the filter parameter is grade. Organisation filters use IDs selected through lookups rather than ambiguous names.

**DIR-02 — Search modes.** Table search narrows the current type by name, email or phone; students additionally support parent name and email. Global quick search groups active results across all four types by name, email or phone. Require at least two characters for global search, with five results per type by default. Lookups return only ID, name and city, match part of a name ignoring case and sort by name. Default lookup limit 20; valid search and lookup limits 1–50. Debounce typing by 300 ms and discard stale responses.

**DIR-03 — Results.** Use server paging, sorting and totals. API pages start at zero. The table offers 10, 25 or 50 rows, with sortable name, email and city columns. Send a plain value such as name,asc only after choosing a sort. Invalid sort or enum values must return 400, not 500. Provide loading placeholders, an empty state and Retry on failure. A row opens the profile preview; checkboxes and action menus must not trigger that navigation.

**DIR-04 — Selection.** Select individual rows or the current page. Once the page is selected, offer all matching records across pages. Request IDs using the same filters as the list. Maintain exclusions when rows are unticked, show the current count and provide Clear selection. Reset stale selection when the matching set changes. The API caps matches at 50,000 and returns 422 if too broad. Ask the user to narrow filters, not silently truncate.

Example: 63 active students match the filters. Select 25 on page one, expand to all 63, then untick two on another page. The count should be 61. Selection itself changes no contact data. Export to Excel and Send email remain disabled with “Coming in a later phase”.

## 8. API reference for acceptance

Base URL: http://localhost:8080/api/v1. Paths below are relative to that base. In a path, {type} means students, schools, mentors or centres, unless restricted below. Refer to the [live OpenAPI specification](http://localhost:8080/v3/api-docs) for complete request schemas and [Swagger UI](http://localhost:8080/swagger-ui.html) for interactive testing.

| Method | Path | Purpose |
|---|---|---|
| GET | /system/ping | Public application/database check; V5 baseline: UP, publicTables 21 including Flyway history, latestMigration 5 |
| POST | /auth/login, /auth/refresh, /auth/logout | Start, renew or end session |
| GET | /auth/me | Current user |
| GET, POST | /users | List or create accounts |
| PUT | /users/{id} | Update email or full name |
| PATCH | /users/{id}/role, /users/{id}/enabled | Change role or access |
| POST | /users/{id}/reset-password | Admin password reset |
| GET, POST | /{type} | Paged list or create |
| GET, PUT | /{type}/{id} | Read or versioned update |
| POST | /{type}/check-duplicates | Student hardMatches and softMatches; other types return matching records |
| POST | /{type}/{id}/archive, /{type}/{id}/restore | Change lifecycle state |
| GET, POST | /schools/{id}/contact-persons | List or add a contact person |
| PUT, DELETE | /schools/{id}/contact-persons/{personId} | Edit or remove a contact person |
| PUT, DELETE | /mentors/{id}/schools/{schoolId}, /mentors/{id}/centres/{centreId} | Link or unlink mentor |
| PUT, DELETE | /students/{id}/centres/{centreId} | Set or remove centre membership |
| GET | /schools/{id}/students, /schools/{id}/mentors | Related people, paged |
| GET | /centres/{id}/students, /centres/{id}/mentors | Related people, paged |
| GET | /lookups/{type} | Schools, centres and mentors only |
| GET | /search | Grouped contact results |
| POST | /directory/{type}/ids | Read matching IDs and count using filters and excludeIds |
| GET | /dashboard/summary | totals, archived, recent and emailStats |

### Contract examples

Illustrative only. IDs must reference active records in the test environment. No example is seed data.

**Student creation** — optional student email omitted; parent and centre details included:

```json
{
  "firstName": "Riya",
  "lastName": "Shah",
  "dateOfBirth": "2013-02-28",
  "gradeClass": "8",
  "parentName": "Nisha Shah",
  "parentEmail": "nisha.shah@example.com",
  "city": "Mumbai",
  "schoolId": 12,
  "centres": [
    {"centreId": 9, "primary": true, "joinedOn": "2026-06-10"},
    {"centreId": 14, "primary": false}
  ]
}
```

**Matching student IDs** — same school and grade, one excluded ID:

```json
{
  "filters": {"schoolId": 12, "grade": "8", "status": "ACTIVE"},
  "excludeIds": [37]
}
```

Paged reads return content, page, size, totalElements and totalPages. Matching IDs return count and ids. Mentor summaries use id and name; student centre links use centreId, name, primary, joinedOn and leftOn. Do not interchange these identifiers. In a PUT, submit the editable record fields and the loaded version; do not treat PUT as a one-field patch.

### Error and recovery contract

The standard error contains timestamp, status, code, message, path and fieldErrors (an array of field/message pairs). The frontend also accepts legacy error, message and details responses. Do not show raw JSON, stack traces or credentials in the UI.

| HTTP | Meaning | User action |
|---|---|---|
| 400 | Invalid fields, query, enum, date or sort | Correct the indicated inputs |
| 401 UNAUTHENTICATED | Missing or invalid session | Renew once or sign in |
| 403 FORBIDDEN | Signed in without permission | Explain access restriction; do not retry as authentication failure |
| 404 | Record not found | Return to Directory or reload |
| 409 DUPLICATE | Active match | Offer existing record when its ID is supplied, including existingRecordId in fieldErrors |
| 409 CONCURRENT_MODIFICATION | Stale version | Reload latest record and reapply changes |
| 422 BUSINESS_RULE | Invalid link or overly broad selection | Explain server message and correct selection |
| 500 | Unexpected failure | Friendly message; log method, request path and exception server-side |

## 9. Architecture, storage and safeguards

- **Client:** Angular standalone components, TypeScript, Material, SCSS, reactive forms, signals and RxJS. Shared form, lookup, table, filter, status, dialog and error components. Development proxy forwards /api from port 4200 to 8080.
- **Server:** Java 21, Spring Boot 3.5.x, Spring Security, Spring Data JPA, Hibernate, Maven and springdoc. Controllers handle HTTP, services enforce rules and repositories access data. API records are distinct from stored entities. Use unique OpenAPI schema names so the school form never displays student fields.
- **Persistence:** PostgreSQL 16, database makebot_crm, local host port 5433 mapped to container 5432. Flyway owns schema changes; Hibernate validates and never recreates the schema. Keep V1–V5 immutable. See the [entity relationship diagram](er-diagram.md) and [migration scripts](../backend/src/main/resources/db/migration/).
- **Time:** Set UTC before Spring starts to avoid Windows Asia/Calcutta connection failures. Store timestamps with time zone; dates of birth and membership dates are calendar dates.
- **Integrity:** Joined inheritance uses contacts plus one matching subtype. The subtype contact_id is both primary key and reference to the contact. Use version checks, database uniqueness constraints, a single-primary constraint and transactions. The application must not replace omitted custom_fields JSONB with an empty map.
- **Audit:** Append audit entries for contact creation, updates, archive, restore and relationship changes. Capture action, entity type/ID, acting user, IP, time and relevant old/new JSON. No audit edit/delete workflow. Restrict access because snapshots may contain student and parent information.
- **Efficiency:** Use bounded queries, indexed search, counts, ID-only selection and server pagination. Do not download the full directory to filter in the browser.
- **Privacy:** Never commit secrets or log tokens and passwords. Use synthetic records in tests. Before production, decide retention, backup recovery, access to minors' information, audit access and consent responsibilities.

| Storage group | Tables | Current use |
|---|---|---|
| Identity/configuration | users, refresh_tokens, app_settings | Accounts, sessions and configuration storage |
| Contact core | contacts, schools, centres, mentors, students | Contact identity and subtype details |
| Relationships | school_contact_persons, student_centres, mentor_schools, mentor_centres | People and memberships; student school is on students |
| History | audit_logs | Append-only changes |
| Future email | email_accounts, email_signatures, email_templates, email_campaigns, email_recipients, email_attachments, email_preferences | Schema exists, sending not delivered |

## 10. Acceptance and evidence

Use an isolated test environment and synthetic data. Do not archive real schools or overwrite existing contacts to demonstrate a feature.

| ID | Scenario | Pass condition |
|---|---|---|
| A01 | Sign in with wrong then correct password, refresh browser, log out | Friendly failure, restored session, then protected routes blocked |
| A02 | Open Add and Edit as each role; try direct protected requests | ADMIN/STAFF can edit, VIEWER cannot; anonymous 401, unauthorized role 403 |
| A03 | Create Greenwood High School in Mumbai and Dadar Robotics Centre | Each returns 201 with Location, appears in the correct tab and can be found by lookup |
| A04 | Repeat school name/city in different case; submit blank name or bad PIN | Duplicate 409; invalid input 400; no second record |
| A05 | Add mentor Priya Sharma with two organisations and zero experience | Both links persist; negative experience and invalid email blocked |
| A06 | Add Riya Shah without email, with an active school and two centres | Only one primary survives save and reload; dates retained |
| A07 | Repeat student name and birth date, then repeat a nonempty active email | Soft warning permits creation; hard duplicate does not |
| A08 | Edit each type twice, omitting pre-existing custom fields | Second save uses latest version; stored custom values unchanged |
| A09 | Open same record in two sessions, save one then the other | Second receives conflict; Reload clears stale form and link state |
| A10 | Change a link to an archived target after saving main fields | Clear 422 or partial-save notice; correction does not duplicate successful links |
| A11 | Apply board, centre type, school and centre filters; use Back and refresh | URL restores state; equivalent ID counts agree and exclusions work |
| A12 | Search by phone or email; enter a one-character global query and invalid sort | Active results grouped correctly; bad inputs return 400, never 500 |
| A13 | Archive school with active dependants, then restore | Warning count returned; linked records remain; archived form locked; totals reconcile |
| A14 | Change an edit then navigate away and cancel | Unsaved work retained; successful save clears prompt |
| A15 | Compare OpenAPI school and student create schemas | School has name and pinCode, student has firstName and dateOfBirth; schemas do not collide |
| A16 | Inspect audit history in test database after create, edit, link, unlink and archive | Corresponding actions recorded without mutating prior history |

**Evidence at this baseline:** Maven compile and clean test passed during PRD preparation: 60 tests, 0 failures, 0 errors, 0 skipped. The preceding Phase 7c Angular build succeeded and Chrome reported 29 of 29 tests passing. Frontend HTTP tests use simulated responses. These totals do not certify every acceptance scenario above. A live browser-to-API walkthrough on disposable data, production security review and deployment validation are still outstanding.

### Local review guide — Windows Command Prompt

Prerequisites: Docker Desktop, Java 21, Maven, Node/npm and the local environment settings. Supply POSTGRES_PASSWORD, JWT_SECRET and the initial APP_ADMIN_EMAIL, APP_ADMIN_PASSWORD and APP_ADMIN_NAME securely before startup. Do not put actual secrets in documentation. Use an already provisioned test database for acceptance.

**Backend window:**

```cmd
cd /d C:\makebot-crm
docker compose up -d
cd backend
set SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/makebot_crm
set SPRING_DATASOURCE_USERNAME=postgres
C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd spring-boot:run
```

**Frontend window:**

```cmd
cd /d C:\makebot-crm\frontend
set NODE_USE_SYSTEM_CA=1
npm install
npm start
```

Check [ping](http://localhost:8080/api/v1/system/ping), [health](http://localhost:8080/actuator/health) and [Angular login](http://localhost:4200/login). No database reset or volume deletion is required.

**Repeatable automated checks:**

```cmd
cd /d C:\makebot-crm\backend
C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd -q -DskipTests compile
C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd clean test
cd /d C:\makebot-crm\frontend
npm run build
npm test -- --watch=false
```

## 11. Roadmap and unresolved decisions

The following are **future requirements**, not delivered features or commitments to dates.

| Phase | Intended outcome |
|---|---|
| 8 | Replace profile previews with full record pages. Define which linked contacts, school contact people, edit actions and history are visible to each role. |
| 9 | Connect Gmail using Google OAuth and prove one authorized message can be sent. Never collect Gmail passwords. |
| 10 | Excel import/export with validation, role controls and a defined duplicate policy. |
| 11 | Compose messages and manage reusable templates and drafts. |
| 12 | Bulk campaigns, recipient queue, suppression checks, retry safety and real delivery statistics. |
| 13 | Broader automated and end-to-end coverage, Docker deployment and operational readiness. |

**Existing email design decisions:** One campaign targets one contact type. For students choose PRIMARY, PARENT or BOTH. Store drafts in the CRM. Require unsubscribe and suppression handling. Deduplicate recipients per campaign by case-insensitive email. Queue states are PENDING, PROCESSING, SENT, FAILED and CANCELLED. Use a stable Message-ID per recipient to reduce duplicate sends. Store provider refresh tokens encrypted with AES-256-GCM and an environment-managed key. Bounce and reply tracking are outside scope.

**Decisions before expansion:** Confirm how to handle recipients without an address, how to reconcile uncertain sends under the intended send-only Gmail permissions, who can access archived records and audit details, and where user administration belongs in the UI. Define retention and consent rules before using real student or parent information for campaigns. None of these decisions should block ordinary directory review.

## 12. Source and maintenance notes

This document describes the current working tree, including Phase 7c edits. Update it when a feature moves from storage to API, from API to a screen, or from automated checks to live acceptance. Use the [project instructions](../backend/src/main/java/com/makebot/crm/AGENTS.md), [backend feature packages](../backend/src/main/java/com/makebot/crm/), [frontend routes](../frontend/src/app/app.routes.ts), [record forms](../frontend/src/app/shared/records/), [directory](../frontend/src/app/features/directory/) and [editor tests](../frontend/src/app/features/add/edit.spec.ts) to verify changes. Do not mark a roadmap item as shipped merely because its menu entry or table exists.
