package com.makebot.crm.crm;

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
class StandaloneIntegrationTest {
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

    private String token;
    @BeforeEach void setup() throws Exception {
        jdbc.execute("truncate contacts, tags, crm_tasks, audit_logs restart identity cascade");
        token="Bearer "+adminToken();
    }
    private ResultActions call(String method,String path,Object body)throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .request(org.springframework.http.HttpMethod.valueOf(method),"/api/v1/"+path)
            .header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsBytes(body)));
    }
    private long createId(String path,Object data)throws Exception {
        return idOf(call("POST",path,data).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    @Test void franchiseLifecycle() throws Exception {
        long id=createId("franchisees",Map.of("name","Dadar Robotics","city","Mumbai","franchiseCode","MH-01","franchiseTier","MASTER"));
        String path="franchisees/"+id;
        call("POST","franchisees",Map.of("name","Other","franchiseCode","mh-01")).andExpect(status().isConflict());
        call("POST","franchisees",Map.of("name","DADAR ROBOTICS","city","mumbai")).andExpect(status().isConflict());
        call("PUT",path,Map.of("name","Dadar","version",88)).andExpect(status().isConflict());
        call("GET","lookups/franchisees?q=Dadar",null).andExpect(jsonPath("$[0].franchiseCode").value("MH-01"));
        call("GET","search?q=Dadar",null).andExpect(jsonPath("$.franchisees[0].id").value(id));
        call("POST","directory/franchisees/ids",Map.of("filters",Map.of("franchiseTier","MASTER"))).andExpect(jsonPath("$.count").value(1));
        createId("centres",Map.of("name","Andheri","franchiseeId",id));
        call("GET",path+"/centres",null).andExpect(jsonPath("$.content[0].franchiseeName").value("Dadar Robotics"));
        call("POST",path+"/archive",null).andExpect(jsonPath("$.warningActiveCentres").value(1));
        call("GET","centres?franchiseeId="+id,null).andExpect(jsonPath("$.totalElements").value(1));
        call("POST","centres",Map.of("name","Bandra","franchiseeId",id)).andExpect(status().isUnprocessableEntity());
        call("POST",path+"/restore",null).andExpect(status().isOk());
    }

    @Test void timelineTasksAndAtomicBulk() throws Exception {
        long user=users.findByEmailIgnoreCase("admin@example.com").orElseThrow().getId();
        var ids=new java.util.ArrayList<Long>();
        for(int i=0;i<20;i++)ids.add(createId("students",Map.of("firstName","Asha "+i)));
        long id=ids.getFirst();
        String path="contacts/"+id;
        createId(path+"/activities",Map.of("activityType","NOTE","summary","Term meeting"));
        call("GET",path+"/activities",null).andExpect(jsonPath("$[0].summary").value("Term meeting"));
        long task=createId("tasks",Map.of("contactId",id,"assignedTo",user,"title","Check enrolment","dueDate","2020-01-02"));
        call("GET","tasks?overdue=true",null).andExpect(jsonPath("$[0].overdue").value(true));
        call("PATCH","tasks/"+task,Map.of("status","COMPLETED","version",0)).andExpect(jsonPath("$.completedAt").exists());
        long tag=createId("tags",Map.of("name","Robotics"));
        call("PATCH",path+"/crm",Map.of("version",0,"stage","CONTACTED","tagIds",java.util.List.of(tag))).andExpect(jsonPath("$.tags[0].id").value(tag));
        String bulk="directory/students/bulk-update";
        call("POST",bulk,Map.of("ids",ids,"assignedToUserId",user)).andExpect(jsonPath("$.count").value(20));
        org.junit.jupiter.api.Assertions.assertEquals(20,jdbc.queryForObject("select count(*) from audit_logs where action='BULK_UPDATE'",Integer.class));
        ids.add(1000L);
        call("POST",bulk,Map.of("ids",ids,"stage","DEMO_SCHEDULED")).andExpect(status().isUnprocessableEntity());
        call("GET",path+"/crm",null).andExpect(jsonPath("$.stage").value("CONTACTED")).andExpect(jsonPath("$.assignedToUserId").value(user));
        ensureUser("viewer@test.org","Example123!",Role.VIEWER);
        token="Bearer "+login("viewer@test.org","Example123!");
        call("GET",path+"/audit",null).andExpect(status().isForbidden());
        call("POST",bulk,Map.of("ids",ids,"tagId",tag)).andExpect(status().isForbidden());
    }

    @Test void analyticsAndDrillShareCohort()throws Exception{
        long f=createId("franchisees",Map.of("name","West","city","Mumbai","franchiseTier","MASTER"));
        long c=createId("centres",Map.of("name","Dadar","city","Mumbai","franchiseeId",f));
        long s=createId("schools",Map.of("name","Greenwood","city","Mumbai","board","CBSE"));
        createId("students",Map.of("firstName","Riya","city","Mumbai","schoolId",s,"gradeClass","8","parentPhone","9876543210",
            "centres",java.util.List.of(Map.of("centreId",c,"primary",true))));
        createId("students",Map.of("firstName","Ravi","city","Mumbai"));
        String query="?city=Mumbai&franchiseeId="+f+"&board=CBSE&grade=8";
        call("GET","dashboard/analytics"+query,null).andExpect(status().isOk())
            .andExpect(jsonPath("$.kpis.students.active").value(1)).andExpect(jsonPath("$.kpis.franchisees.active").value(1))
            .andExpect(jsonPath("$.health.phone").value(1)).andExpect(jsonPath("$.kpis.students.sparkline.length()").value(12));
        call("GET","dashboard/drill/students"+query,null).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void dashboardOverviewKeepsItsOwnResponseAndFilters() throws Exception {
        createId("students", Map.of("firstName", "Riya", "city", "Mumbai"));
        createId("students", Map.of("firstName", "Ravi", "city", "Pune"));
        String path = "dashboard/analytics/overview";
        mvc.perform(get("/api/v1/" + path)).andExpect(status().isUnauthorized());

        call("GET", path, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.students.activeCount").value(2))
                .andExpect(jsonPath("$.recentAudit[0].action").exists());

        ensureUser("viewer@test.org", "Example123!", Role.VIEWER);
        token = "Bearer " + login("viewer@test.org", "Example123!");
        String today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
        call("GET", path + "?city=Mumbai&dateFrom=" + today + "&dateTo=" + today, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.students.activeCount").value(1))
                .andExpect(jsonPath("$.byCity[0].label").value("Mumbai"))
                .andExpect(jsonPath("$.recentAudit").isEmpty());
    }

    private long idOf(String body)throws Exception{return mapper.readTree(body).get("id").asLong();}
    private String adminToken()throws Exception{return login("admin@example.com","AdminPass123!");}
    private String login(String email,String password)throws Exception{String body=mapper.writeValueAsString(Map.of("email",email,"password",password)); JsonNode json=mapper.readTree(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()); return json.get("accessToken").asText();}
    private void ensureUser(String email,String password,Role role){Optional<User> existing=users.findByEmailIgnoreCase(email);if(existing.isEmpty())users.save(new User(email,encoder.encode(password),email,role));}
}
