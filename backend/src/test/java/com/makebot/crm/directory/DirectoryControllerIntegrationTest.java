package com.makebot.crm.directory;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.User;
import com.makebot.crm.user.UserRepository;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DirectoryControllerIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_crm").withUsername("postgres").withPassword("postgres");
    static { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); POSTGRES.start(); }
    @AfterAll static void stopPostgres() { POSTGRES.stop(); }
    @DynamicPropertySource static void databaseProperties(DynamicPropertyRegistry registry) {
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
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach void cleanContacts() { jdbc.execute("TRUNCATE TABLE contacts, audit_logs RESTART IDENTITY CASCADE"); }

    @Test void lookupsOnlyReturnActiveAndRespectLimit() throws Exception {
        String token = adminToken();
        createSchool(token, "Active School", "active.school@example.com").andExpect(status().isCreated());
        createSchool(token, "Archived School", "archived.school@example.com").andExpect(status().isCreated());
        archiveSchool(token, 2);
        mvc.perform(get("/api/v1/lookups/schools").param("q", "School").param("limit", "1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Active School"));
    }

    @Test void searchGroupsByTypeAndFindsEmailAndPhone() throws Exception {
        String token = adminToken();
        createSchool(token, "Search School", "findme.school@example.com").andExpect(status().isCreated());
        mvc.perform(get("/api/v1/search").param("q", "findme.school@example.com").param("limit", "5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schools[0].name").value("Search School"));
        mvc.perform(get("/api/v1/search").param("q", "9876543210").param("limit", "5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schools[0].name").value("Search School"));
    }

    @Test void oneCharacterSearchReturns400() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", "a").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test void directoryIdsMatchListAndExcludeIds() throws Exception {
        String token = adminToken();
        createSchool(token, "Directory School", "directory.school@example.com").andExpect(status().isCreated());
        mvc.perform(post("/api/v1/directory/schools/ids").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"filters\":{\"q\":\"Directory\"},\"excludeIds\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/v1/schools").param("q", "Directory").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/v1/directory/schools/ids").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"filters\":{\"q\":\"Directory\"},\"excludeIds\":[1]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
    }

    @Test void noTokenIs401ViewerCanReadAndDashboardCountsActiveAndArchived() throws Exception {
        mvc.perform(get("/api/v1/dashboard/summary")).andExpect(status().isUnauthorized());
        String token = adminToken();
        createSchool(token, "Dashboard School", "dashboard.school@example.com").andExpect(status().isCreated());
        archiveSchool(token, 1);
        ensureUser("viewer-directory@example.com", "ViewerPass123!", Role.VIEWER);
        String viewer = loginToken("viewer-directory@example.com", "ViewerPass123!");
        mvc.perform(get("/api/v1/dashboard/summary").header("Authorization", "Bearer " + viewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totals.schools").value(0))
                .andExpect(jsonPath("$.archived.schools").value(1));
    }

    private org.springframework.test.web.servlet.ResultActions createSchool(String token, String name, String email) throws Exception {
        String body = "{\"name\":\"" + name + "\",\"board\":\"CBSE\",\"email\":\"" + email
                + "\",\"phone\":\"9876543210\",\"address\":\"12 MG Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400001\",\"website\":\"https://example.com\"}";
        return mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
    private void archiveSchool(String token, long id) throws Exception {
        mvc.perform(post("/api/v1/schools/" + id + "/archive").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "schools, board, CBSE, ICSE",
            "centres, centreType, Robotics, Language"
    })
    void listAndDirectoryApplyTheSameFilter(String type, String field, String match, String other) throws Exception {
        String bearer = "Bearer " + adminToken();
        String path = "/api/v1/" + type;
        long expectedId = createRecord(path, bearer, "Greenwood", "Mumbai", field, match);
        createRecord(path, bearer, "Hillview", "Mumbai", field, other);
        createRecord(path, bearer, "Lakeside", "Pune", field, match);

        String value = " " + match.toLowerCase(java.util.Locale.ROOT) + " ";
        mvc.perform(get(path).header("Authorization", bearer)
                        .param("city", "Mumbai").param(field, value).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) expectedId));

        var filters = java.util.Map.of("city", "Mumbai", field, value);
        mvc.perform(post("/api/v1/directory/{type}/ids", type).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("filters", filters))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.ids[0]").value((int) expectedId));

        mvc.perform(get(path).header("Authorization", bearer).param(field, " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    private long createRecord(String path, String bearer, String name, String city,
                              String field, String value) throws Exception {
        var body = java.util.Map.of("name", name, "city", city, field, value);
        var response = mvc.perform(post(path).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return objectMapper.readTree(response.getContentAsString()).get("id").asLong();
    }

    @ParameterizedTest
    @ValueSource(strings = {"schools", "centres", "mentors", "students"})
    void phoneUpdatePreservesCustomFields(String type) throws Exception {
        String bearer = "Bearer " + adminToken();
        String path = "/api/v1/" + type;
        var body = objectMapper.createObjectNode();
        if (type.equals("schools") || type.equals("centres")) {
            body.put("name", "Greenwood Academy");
        } else {
            body.put("firstName", "Asha");
        }
        body.put("email", "asha@example.com").put("phone", "9876543210");
        var response = mvc.perform(post(path).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var created = objectMapper.readTree(response.getContentAsString());
        long id = created.required("id").asLong();

        // Seed only the disposable test database: not all create DTOs accept custom fields.
        var original = objectMapper.readTree("""
                {"region":"West","preferences":{"robotics":true},"groups":[1,2]}
                """);
        jdbc.update("update contacts set custom_fields = cast(? as jsonb) where id = ?", original.toString(), id);
        body.put("phone", "9876543211").put("version", created.required("version").asLong());
        mvc.perform(put(path + "/{id}", id).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("9876543211"));
        assertEquals(original, storedCustomFields(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"schools", "centres"})
    void explicitCustomFieldsReplaceExistingValues(String type) throws Exception {
        String bearer = "Bearer " + adminToken();
        String path = "/api/v1/" + type;
        var body = objectMapper.createObjectNode().put("name", "Greenwood Academy");
        body.putObject("customFields").put("region", "West");
        var response = mvc.perform(post(path).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var created = objectMapper.readTree(response.getContentAsString());
        long id = created.required("id").asLong();
        assertEquals(body.get("customFields"), storedCustomFields(id));
        body.put("version", created.required("version").asLong());
        body.putObject("customFields").put("district", "Mumbai");
        mvc.perform(put(path + "/{id}", id).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk());
        assertEquals(body.get("customFields"), storedCustomFields(id));
    }

    private JsonNode storedCustomFields(long id) throws Exception {
        return objectMapper.readTree(jdbc.queryForObject(
                "select custom_fields::text from contacts where id = ?", String.class, id));
    }

    private String adminToken() throws Exception { return loginToken("admin@example.com", "AdminPass123!"); }
    private String loginToken(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of("email", email, "password", password));
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response); return json.get("accessToken").asText();
    }
    private void ensureUser(String email, String password, Role role) {
        Optional<User> existing = users.findByEmailIgnoreCase(email);
        if (existing.isEmpty()) users.save(new User(email, passwordEncoder.encode(password), email, role));
    }
}
