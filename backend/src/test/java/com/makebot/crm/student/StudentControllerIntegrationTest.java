package com.makebot.crm.student;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StudentControllerIntegrationTest {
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
    @Autowired PasswordEncoder encoder; @Autowired JdbcTemplate jdbc;
    @BeforeEach void clean() { jdbc.execute("TRUNCATE TABLE contacts, audit_logs RESTART IDENTITY CASCADE"); }

    @Test void createWithAndWithoutSchoolReturns201() throws Exception {
        String token = adminToken(); create(token, student("Aarav", "Mehta", "aarav@example.com", null)).andExpect(status().isCreated());
        long school = createSchool(token);
        create(token, student("Diya", "Shah", "diya@example.com", school)).andExpect(status().isCreated()).andExpect(jsonPath("$.school.id").value(school));
    }
    @Test void duplicateEmailReturns409() throws Exception { String t=adminToken(); create(t,student("A","B","same@example.com",null)).andExpect(status().isCreated()); create(t,student("C","D","SAME@example.com",null)).andExpect(status().isConflict()); }
    @Test void softDuplicateReturnsWarningAnd201() throws Exception { String t=adminToken(); String a=student("Aarav","Mehta","one@example.com",null).replace("2020-05-10","2009-05-10"); create(t,a).andExpect(status().isCreated()); create(t,student("Aarav","Mehta","two@example.com",null).replace("2020-05-10","2009-05-10")).andExpect(status().isCreated()).andExpect(jsonPath("$.warnings[0]").exists()); }
    @Test void invalidInputReturns400() throws Exception { String t=adminToken(); create(t,student("","Mehta","bad@example.com",null)).andExpect(status().isBadRequest()); create(t,student("A","M","bad-email",null)).andExpect(status().isBadRequest()); create(t,student("A","M","future@example.com",null).replace("2020-05-10","2999-01-01")).andExpect(status().isBadRequest()); create(t,student("A","M","gender@example.com",null).replace("\"gender\":null","\"gender\":\"UNKNOWN\"")).andExpect(status().isBadRequest()); }
    @Test void invalidSortViewerAndAnonymousAreRejected() throws Exception { String t=adminToken(); mvc.perform(get("/api/v1/students").param("sort","[\"name,asc\"]").header("Authorization","Bearer "+t)).andExpect(status().isBadRequest()); ensureUser("viewer@example.com","ViewerPass123!",Role.VIEWER); create(login("viewer@example.com","ViewerPass123!"),student("A","M","viewer-student@example.com",null)).andExpect(status().isForbidden()); mvc.perform(post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(student("A","M","anonymous-student@example.com",null))).andExpect(status().isUnauthorized()); }
    @Test void staffCannotArchiveAdminCanArchive() throws Exception { String t=adminToken(); ensureUser("staff@example.com","StaffPass123!",Role.STAFF); long id=idOf(create(t,student("A","M","archive@example.com",null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); mvc.perform(post("/api/v1/students/"+id+"/archive").header("Authorization","Bearer "+login("staff@example.com","StaffPass123!"))).andExpect(status().isForbidden()); mvc.perform(post("/api/v1/students/"+id+"/archive").header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED")); }
    @Test void centreLinkUnlinkAndSecondPrimaryWork() throws Exception { String t=adminToken(); long c1=createCentre(t),c2=createCentre(t); long s=idOf(create(t,student("A","M","links@example.com",null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); link(t,s,c1,true); link(t,s,c2,true); Integer count=jdbc.queryForObject("select count(*) from student_centres where student_id=? and is_primary",Integer.class,s); assertEquals(1,count); mvc.perform(delete("/api/v1/students/"+s+"/centres/"+c1).header("Authorization","Bearer "+t)).andExpect(status().isNoContent()); }
    @Test void archivedCentreAndSchoolAreRejected() throws Exception { String t=adminToken(); long centre=createCentre(t); mvc.perform(post("/api/v1/centres/"+centre+"/archive").header("Authorization","Bearer "+t)).andExpect(status().isOk()); long s=idOf(create(t,student("A","M","archived-centre@example.com",null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); mvc.perform(put("/api/v1/students/"+s+"/centres/"+centre).header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content("{\"primary\":true}")).andExpect(status().isUnprocessableEntity()); long school=createSchool(t); mvc.perform(post("/api/v1/schools/"+school+"/archive").header("Authorization","Bearer "+t)).andExpect(status().isOk()); create(t,student("A","M","archived-school@example.com",school)).andExpect(status().isUnprocessableEntity()); }
    @Test void filtersAndLookupWork() throws Exception { String t=adminToken(); long school=createSchool(t),centre=createCentre(t); long s=idOf(create(t,student("A","M","filter@example.com",school).replace("\"centres\":[]", "\"centres\":[{\"centreId\":"+centre+",\"primary\":true}]" )).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); mvc.perform(get("/api/v1/students").param("schoolId",String.valueOf(school)).header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)); mvc.perform(get("/api/v1/students").param("centreId",String.valueOf(centre)).header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)); mvc.perform(get("/api/v1/schools/"+school+"/students").header("Authorization","Bearer "+t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)); }
    @Test void wrongVersionReturns409AndAuditExists() throws Exception { String t=adminToken(); long id=idOf(create(t,student("A","M","version@example.com",null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()); String update=student("A","M","version@example.com",null).replace("}",",\"version\":999}"); mvc.perform(put("/api/v1/students/"+id).header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isConflict()); Integer creates=jdbc.queryForObject("select count(*) from audit_logs where action='CREATE' and entity_type='STUDENT'",Integer.class); assertEquals(1,creates); }

    private org.springframework.test.web.servlet.ResultActions create(String t,String body) throws Exception { return mvc.perform(post("/api/v1/students").header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content(body)); }
    private void link(String t,long s,long c,boolean primary) throws Exception { mvc.perform(put("/api/v1/students/"+s+"/centres/"+c).header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content("{\"primary\":"+primary+",\"joinedOn\":\"2024-01-01\"}")).andExpect(status().isOk()); }
    private String student(String f,String l,String e,Long school){return "{\"firstName\":\""+f+"\",\"lastName\":\""+l+"\",\"email\":\""+e+"\",\"phone\":\"9876543210\",\"dateOfBirth\":\"2020-05-10\",\"gender\":null,\"gradeClass\":\"Grade 8\",\"parentName\":\"Neha Mehta\",\"parentEmail\":\"parent@example.com\",\"parentPhone\":\"9876501234\",\"schoolId\":"+(school==null?"null":school)+",\"address\":\"12 MG Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"notes\":\"After-school support\",\"centres\":[]}";}
    private long createSchool(String t)throws Exception{return idOf(mvc.perform(post("/api/v1/schools").header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"School "+System.nanoTime()+"\",\"board\":\"CBSE\",\"email\":\"school"+System.nanoTime()+"@example.com\",\"phone\":\"9876543210\",\"address\":\"12 MG Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400001\",\"website\":\"https://school.example.com\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());}
    private long createCentre(String t)throws Exception{return idOf(mvc.perform(post("/api/v1/centres").header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Centre "+System.nanoTime()+"\",\"centreType\":\"Coaching\",\"email\":\"centre"+System.nanoTime()+"@example.com\",\"phone\":\"9123456780\",\"address\":\"45 Link Road\",\"city\":\"Mumbai\",\"state\":\"Maharashtra\",\"pinCode\":\"400053\",\"managerName\":\"Priya Nair\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());}
    private long idOf(String body)throws Exception{return mapper.readTree(body).get("id").asLong();}
    private String adminToken()throws Exception{return login("admin@example.com","AdminPass123!");}
    private String login(String e,String p)throws Exception{String body=mapper.writeValueAsString(Map.of("email",e,"password",p));JsonNode j=mapper.readTree(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());return j.get("accessToken").asText();}
    private void ensureUser(String e,String p,Role role){Optional<User> x=users.findByEmailIgnoreCase(e);if(x.isEmpty())users.save(new User(e,encoder.encode(p),e,role));}
}
