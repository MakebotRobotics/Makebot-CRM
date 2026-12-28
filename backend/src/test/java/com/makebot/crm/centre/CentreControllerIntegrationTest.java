package com.makebot.crm.centre;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CentreControllerIntegrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_crm").withUsername("postgres").withPassword("postgres");
    static { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); POSTGRES.start(); }
    @AfterAll static void stopPostgres() { POSTGRES.stop(); }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("JWT_SECRET", () -> "integration-test-secret-key-2026-long-enough");
        r.add("APP_ADMIN_EMAIL", () -> "admin@example.com"); r.add("APP_ADMIN_PASSWORD", () -> "AdminPass123!");
        r.add("APP_ADMIN_NAME", () -> "Administrator");
    }
    @Autowired MockMvc mvc; @Autowired ObjectMapper mapper; @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder; @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    private static final String JSON = "{\"name\":\"Andheri Learning Centre\",\"centreType\":\"Coaching\",\"email\":\"andheri@example.com\",\"phone\":\"9123456780\",\"address\":\"45 Link Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400053\",\"managerName\":\"Priya Nair\",\"notes\":\"Weekday classes\"}";
    @BeforeEach void clean() { jdbc.execute("TRUNCATE TABLE contacts, audit_logs RESTART IDENTITY CASCADE"); }

    @Test void createReturns201() throws Exception { create(adminToken(), JSON).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Andheri Learning Centre")); }
    @Test void duplicateReturns409() throws Exception { String t=adminToken(); create(t,JSON).andExpect(status().isCreated()); create(t,JSON).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE")); }
    @Test void blankNameReturns400WithFieldError() throws Exception { create(adminToken(),JSON.replace("Andheri Learning Centre","")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR")).andExpect(jsonPath("$.fieldErrors[0].field").value("name")); }
    @Test void viewerCreateIs403AndNoTokenIs401() throws Exception { ensureUser("viewer@example.com","ViewerPass123!",Role.VIEWER); create(login("viewer@example.com","ViewerPass123!"),JSON).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN")); createWithoutToken(JSON).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED")); }
    @Test void staffCannotArchiveAndAdminCanArchive() throws Exception { String t=adminToken(); ensureUser("staff@example.com","StaffPass123!",Role.STAFF); long id=idOf(create(t,JSON).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); mvc.perform(post("/api/v1/centres/"+id+"/archive").header("Authorization","Bearer "+login("staff@example.com","StaffPass123!"))).andExpect(status().isForbidden()); mvc.perform(post("/api/v1/centres/"+id+"/archive").header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED")); }
    @Test void searchAndFilterWork() throws Exception { String t=adminToken(); create(t,JSON).andExpect(status().isCreated()); mvc.perform(get("/api/v1/centres").param("q","Andheri").header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)); mvc.perform(get("/api/v1/centres").param("city","Mumbai").param("state","Maharashtra").header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)); }
    @Test void invalidSortReturns400() throws Exception { mvc.perform(get("/api/v1/centres").param("sort","[\"string\"]").header("Authorization","Bearer "+adminToken())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid sort field")); }
    @Test void wrongVersionReturns409() throws Exception { String t=adminToken(); long id=idOf(create(t,JSON).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); String update=JSON.substring(0,JSON.length()-1)+",\"version\":999}"; mvc.perform(put("/api/v1/centres/"+id).header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION")); }
    @Test void auditRowsExist() throws Exception { create(adminToken(),JSON).andExpect(status().isCreated()); Integer count=jdbc.queryForObject("select count(*) from audit_logs where action='CREATE' and entity_type='CENTRE'",Integer.class); org.junit.jupiter.api.Assertions.assertEquals(1,count); }

    private ResultActions create(String token,String body)throws Exception{return mvc.perform(post("/api/v1/centres").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(body));}
    private ResultActions createWithoutToken(String body)throws Exception{return mvc.perform(post("/api/v1/centres").contentType(MediaType.APPLICATION_JSON).content(body));}
    private long idOf(String body)throws Exception{return mapper.readTree(body).get("id").asLong();}
    private String adminToken()throws Exception{return login("admin@example.com","AdminPass123!");}
    private String login(String email,String password)throws Exception{String body=mapper.writeValueAsString(Map.of("email",email,"password",password)); JsonNode json=mapper.readTree(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()); return json.get("accessToken").asText();}
    private void ensureUser(String email,String password,Role role){Optional<User> existing=users.findByEmailIgnoreCase(email);if(existing.isEmpty())users.save(new User(email,encoder.encode(password),email,role));}
}
