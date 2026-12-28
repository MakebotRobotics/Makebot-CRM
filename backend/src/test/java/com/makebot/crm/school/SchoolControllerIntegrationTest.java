package com.makebot.crm.school;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.User;
import com.makebot.crm.user.UserRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SchoolControllerIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_crm")
            .withUsername("postgres")
            .withPassword("postgres");

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        POSTGRES.start();
    }

    @AfterAll
    static void stopPostgres() {
        POSTGRES.stop();
    }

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
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private static final String SCHOOL_JSON = """
            {"name":"Greenwood High School","board":"CBSE","email":"office@greenwood.example.com","phone":"9876543210",
             "address":"12 MG Road","city":"Mumbai","state":"Maharashtra","pinCode":"400001","website":"https://greenwood.example.com"}
            """;

    @BeforeEach
    void cleanContacts() {
        jdbc.execute("TRUNCATE TABLE contacts, audit_logs RESTART IDENTITY CASCADE");
    }

    @Test
    void adminCanCreateSchoolThroughController() throws Exception {
        mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON).content(SCHOOL_JSON))
                .andExpect(status().isCreated());
    }

    @Test
    void duplicateSchoolReturns409() throws Exception {
        String token = adminToken();
        create(token).andExpect(status().isCreated());
        create(token).andExpect(status().isConflict());
    }

    @Test
    void blankNameReturns400() throws Exception {
        mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON).content(SCHOOL_JSON.replace("Greenwood High School", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viewerCannotCreateSchool() throws Exception {
        ensureUser("viewer@example.com", "ViewerPass123!", Role.VIEWER);
        mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + loginToken("viewer@example.com", "ViewerPass123!"))
                        .contentType(MediaType.APPLICATION_JSON).content(SCHOOL_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void noTokenReturns401() throws Exception {
        mvc.perform(post("/api/v1/schools").contentType(MediaType.APPLICATION_JSON).content(SCHOOL_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidSchoolSortReturns400() throws Exception {
        mvc.perform(get("/api/v1/schools").param("sort", "[\"name,asc\"]")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort field"));
    }

    @Test
    void invalidCentreSortReturns400() throws Exception {
        mvc.perform(get("/api/v1/centres").param("sort", "[\"name,asc\"]")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort field"));
    }

    @Test
    void openApiUsesUniqueFeatureSchemas() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.Create").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.Update").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.Response").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.SchoolCreateRequest.properties.name").exists())
                .andExpect(jsonPath("$.components.schemas.SchoolCreateRequest.properties.pinCode").exists())
                .andExpect(jsonPath("$.components.schemas.SchoolCreateRequest.properties.firstName").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.StudentCreateRequest.properties.firstName").exists())
                .andExpect(jsonPath("$.components.schemas.StudentCreateRequest.properties.dateOfBirth").exists());
    }

    private org.springframework.test.web.servlet.ResultActions create(String token) throws Exception {
        return mvc.perform(post("/api/v1/schools").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(SCHOOL_JSON));
    }

    private String adminToken() throws Exception { return loginToken("admin@example.com", "AdminPass123!"); }

    private String loginToken(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of("email", email, "password", password));
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.get("accessToken").asText();
    }

    private void ensureUser(String email, String password, Role role) {
        Optional<User> existing = users.findByEmailIgnoreCase(email);
        if (existing.isEmpty()) users.save(new User(email, passwordEncoder.encode(password), email, role));
    }
}
