erDiagram

&#x20;   USERS ||--o{ AUDIT\_LOGS : performs

&#x20;   USERS ||--o{ EMAIL\_CAMPAIGNS : creates

&#x20;   USERS ||--o{ EMAIL\_TEMPLATES : owns



&#x20;   CONTACTS ||--o| STUDENTS : "is-a (1:1)"

&#x20;   CONTACTS ||--o| SCHOOLS : "is-a (1:1)"

&#x20;   CONTACTS ||--o| MENTORS : "is-a (1:1)"

&#x20;   CONTACTS ||--o| CENTRES : "is-a (1:1)"

&#x20;   CONTACTS ||--o{ EMAIL\_RECIPIENTS : "receives"

&#x20;   CONTACTS ||--o{ EMAIL\_PREFERENCES : "opt-out"



&#x20;   SCHOOLS ||--o{ STUDENTS : enrols

&#x20;   SCHOOLS ||--o{ SCHOOL\_CONTACT\_PERSONS : has

&#x20;   STUDENTS ||--o{ STUDENT\_CENTRES : attends

&#x20;   CENTRES  ||--o{ STUDENT\_CENTRES : hosts

&#x20;   MENTORS  ||--o{ MENTOR\_SCHOOLS : "works with"

&#x20;   SCHOOLS  ||--o{ MENTOR\_SCHOOLS : "has"

&#x20;   MENTORS  ||--o{ MENTOR\_CENTRES : "works at"

&#x20;   CENTRES  ||--o{ MENTOR\_CENTRES : "has"



&#x20;   EMAIL\_ACCOUNTS ||--o{ EMAIL\_CAMPAIGNS : "sends via"

&#x20;   EMAIL\_TEMPLATES ||--o{ EMAIL\_CAMPAIGNS : "based on (optional)"

&#x20;   EMAIL\_CAMPAIGNS ||--o{ EMAIL\_RECIPIENTS : contains

&#x20;   EMAIL\_CAMPAIGNS ||--o{ EMAIL\_ATTACHMENTS : has

&#x20;   EMAIL\_TEMPLATES ||--o{ EMAIL\_ATTACHMENTS : "may have"

