package com.makebot.crm.mentor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.User;
import com.makebot.crm.user.UserRepository;
import java.util.Map;
import java.util.Optional;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MentorControllerIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_crm").withUsername("postgres").withPassword("postgres");
    static { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); POSTGRES.start(); }

    @AfterAll static void stopPostgres() { POSTGRES.stop(); }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("JWT_SECRET", () -> "integration-test-secret-key-2026-long-enough");
        registry.add("APP_ADMIN_EMAIL", () -> "admin@example.com");
        registry.add("APP_ADMIN_PASSWORD", () -> "AdminPass123!");
        registry.add("APP_ADMIN_NAME", () -> "Administrator");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void cleanContacts() { jdbc.execute("TRUNCATE TABLE contacts, audit_logs RESTART IDENTITY CASCADE"); }

    @Test
    void createReturns201() throws Exception {
        createMentor(adminToken(), mentorJson("Riya", "Sharma", "riya.sharma@example.com"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.firstName").value("Riya"));
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        String token = adminToken();
        createMentor(token, mentorJson("Riya", "Sharma", "duplicate@example.com")).andExpect(status().isCreated());
        createMentor(token, mentorJson("Anil", "Verma", "DUPLICATE@example.com")).andExpect(status().isConflict());
    }

    @Test
    void invalidInputReturns400() throws Exception {
        String token = adminToken();
        createMentor(token, mentorJson("", "Sharma", "bad@example.com")).andExpect(status().isBadRequest());
        createMentor(token, mentorJson("Riya", "Sharma", "not-an-email")).andExpect(status().isBadRequest());
    }

    @Test
    void invalidSortReturns400() throws Exception {
        mvc.perform(get("/api/v1/mentors").param("sort", "[\"name,asc\"]")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid sort field"));
    }

    @Test
    void viewerCreateIsForbiddenAndNoTokenIsUnauthorized() throws Exception {
        ensureUser("viewer@example.com", "ViewerPass123!", Role.VIEWER);
        createMentor(loginToken("viewer@example.com", "ViewerPass123!"), mentorJson("Riya", "Sharma", "viewer@example.com"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/mentors").contentType(MediaType.APPLICATION_JSON)
                        .content(mentorJson("Riya", "Sharma", "anonymous@example.com")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staffCannotArchiveAndAdminCanArchive() throws Exception {
        ensureUser("staff@example.com", "StaffPass123!", Role.STAFF);
        String id = createMentor(adminToken(), mentorJson("Riya", "Sharma", "archive@example.com"))
                .andReturn().getResponse().getContentAsString();
        String mentorId = objectMapper.readTree(id).get("id").asText();
        mvc.perform(post("/api/v1/mentors/" + mentorId + "/archive")
                        .header("Authorization", "Bearer " + loginToken("staff@example.com", "StaffPass123!")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/mentors/" + mentorId + "/archive")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    @Test
    void linkAndUnlinkSchoolAndCentreWork() throws Exception {
        String token = adminToken();
        long schoolId = createSchool(token);
        long centreId = createCentre(token);
        createMentor(token, mentorJson("Riya", "Sharma", "links@example.com"));
        long mentorId = lastId;
        mvc.perform(put("/api/v1/mentors/" + mentorId + "/schools/" + schoolId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"Counsellor\",\"since\":\"2024-01-15\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/mentors/" + mentorId + "/centres/" + centreId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"Advisor\",\"since\":\"2024-02-01\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/mentors/" + mentorId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schools.length()").value(1))
                .andExpect(jsonPath("$.schools[0].id").value((int) schoolId))
                .andExpect(jsonPath("$.schools[0].name").value("Greenwood High School"))
                .andExpect(jsonPath("$.schools[0].role").value("Counsellor"))
                .andExpect(jsonPath("$.schools[0].since").value("2024-01-15"))
                .andExpect(jsonPath("$.centres.length()").value(1))
                .andExpect(jsonPath("$.centres[0].id").value((int) centreId))
                .andExpect(jsonPath("$.centres[0].name").value("Andheri Learning Centre"))
                .andExpect(jsonPath("$.centres[0].role").value("Advisor"))
                .andExpect(jsonPath("$.centres[0].since").value("2024-02-01"));
        mvc.perform(get("/api/v1/centres/" + centreId + "/mentors").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete("/api/v1/mentors/" + mentorId + "/schools/" + schoolId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/mentors/" + mentorId + "/centres/" + centreId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void openApiDocumentsMentorRelationshipDetails() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.MentorResponse.properties.schools.items['$ref']")
                        .value("#/components/schemas/MentorRelationshipSummary"))
                .andExpect(jsonPath("$.components.schemas.MentorResponse.properties.centres.items['$ref']")
                        .value("#/components/schemas/MentorRelationshipSummary"))
                .andExpect(jsonPath("$.components.schemas.MentorRelationshipSummary.properties.role.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.MentorRelationshipSummary.properties.since.format").value("date"));
    }

    private long lastId;

    @Test
    void archivedSchoolCannotBeLinked() throws Exception {
        String token = adminToken(); long schoolId = createSchool(token); createMentor(token, mentorJson("Riya", "Sharma", "archived-link@example.com")); long mentorId = lastId;
        mvc.perform(post("/api/v1/schools/" + schoolId + "/archive").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(put("/api/v1/mentors/" + mentorId + "/schools/" + schoolId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("BUSINESS_RULE"));
    }

    @Test
    void schoolFilterAndLookupEndpointsWork() throws Exception {
        String token = adminToken(); long schoolId = createSchool(token);
        createMentor(token, mentorJson("Riya", "Sharma", "filter@example.com")); long mentorId = lastId;
        mvc.perform(put("/api/v1/mentors/" + mentorId + "/schools/" + schoolId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"));
        mvc.perform(get("/api/v1/mentors").param("schoolId", String.valueOf(schoolId)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/schools/" + schoolId + "/mentors").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void wrongVersionReturns409() throws Exception {
        String token = adminToken(); String body = createMentor(token, mentorJson("Riya", "Sharma", "version@example.com"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(body).get("id").asLong();
        String update = "{\"firstName\":\"Riya\",\"lastName\":\"Sharma\",\"email\":\"version@example.com\",\"version\":999}";
        mvc.perform(put("/api/v1/mentors/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void auditRowsExist() throws Exception {
        String token = adminToken(); long schoolId = createSchool(token);
        createMentor(token, mentorJsonWithSchool("Riya", "Sharma", "audit@example.com", schoolId));
        Integer creates = jdbc.queryForObject("select count(*) from audit_logs where action='CREATE' and entity_type='MENTOR'", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(1, creates);
    }

    private ResultActions createMentor(String token, String body) throws Exception {
        ResultActions result = mvc.perform(post("/api/v1/mentors").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
        if (result.andReturn().getResponse().getStatus() == 201) lastId = objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
        return result;
    }
    private String mentorJson(String first, String last, String email) { return "{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"email\":\"" + email + "\",\"phone\":\"9876543210\",\"designation\":\"Career Counsellor\",\"specialisation\":\"STEM\",\"experienceYears\":7.5,\"city\":\"Mumbai\",\"notes\":\"Available on weekdays\"}"; }
    private String mentorJsonWithSchool(String first, String last, String email, long schoolId) { return mentorJson(first, last, email).replace("}", ",\"schoolIds\":[" + schoolId + "]}"); }
    private long createSchool(String token) throws Exception { String body = "{\"name\":\"Greenwood High School\",\"board\":\"CBSE\",\"email\":\"school" + System.nanoTime() + "@example.com\",\"phone\":\"9876543210\",\"address\":\"12 MG Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400001\",\"website\":\"https://greenwood.example.com\"}"; return idOf(mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); }
    private long createCentre(String token) throws Exception { String body = "{\"name\":\"Andheri Learning Centre\",\"centreType\":\"Coaching\",\"email\":\"centre" + System.nanoTime() + "@example.com\",\"phone\":\"9123456780\",\"address\":\"45 Link Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400053\",\"managerName\":\"Priya Nair\"}"; return idOf(mvc.perform(post("/api/v1/centres").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); }
    private long idOf(String body) throws Exception { return objectMapper.readTree(body).get("id").asLong(); }
    private String adminToken() throws Exception { return loginToken("admin@example.com", "AdminPass123!"); }
    private String loginToken(String email, String password) throws Exception { String body = objectMapper.writeValueAsString(Map.of("email", email, "password", password)); String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(); JsonNode json = objectMapper.readTree(response); return json.get("accessToken").asText(); }
    private void ensureUser(String email, String password, Role role) { Optional<User> existing = users.findByEmailIgnoreCase(email); if (existing.isEmpty()) users.save(new User(email, passwordEncoder.encode(password), email, role)); }
}
