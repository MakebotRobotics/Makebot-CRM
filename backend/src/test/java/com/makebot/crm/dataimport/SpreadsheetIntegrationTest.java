package com.makebot.crm.dataimport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "JWT_SECRET=spreadsheet-fixture-signing-secret-long-enough",
        "APP_ADMIN_EMAIL=admin@example.com", "APP_ADMIN_PASSWORD=test-password-only", "APP_ADMIN_NAME=Test Admin"
})
@AutoConfigureMockMvc
@Testcontainers
class SpreadsheetIntegrationTest {
    private static final String IMPORTS = "/api/v1/imports";
    private static final String EXPORTS = "/api/v1/exports";
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_spreadsheet_tests");
    static { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); }

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @org.springframework.boot.test.web.server.LocalServerPort int port;

    @Test
    void stagesDuplicatesWarningsErrorsAndCommitsOnlyOnce() throws Exception {
        create("/api/v1/students", Map.of("firstName", "Earlier", "email", "existing@example.com"));
        String job = upload("students", "First Name,Email,DOB,School,Gender\n"
                + "Riya,riya@example.com,12/06/2013,,\n"
                + "Riya copy,RIYA@example.com,2013-06-12,,\n"
                + "Existing,existing@example.com,2013-06-12,,\n"
                + "Invalid,bad-email,31/02/2013,,ALIEN\n"
                + "Asha,asha@example.com,2014-05-12,Missing School,FEMALE\n");
        mvc.perform(get(job + "/columns").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.mapping.firstName").value(0)).andExpect(jsonPath("$.sampleRows.length()").value(5));
        mvc.perform(put(job + "/mapping").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mapping\":{\"email\":1}}"))
                .andExpect(status().isOk());
        mvc.perform(post(job + "/validate").with(admin())).andExpect(status().isBadRequest());
        map(job, Map.of("firstName", 0, "email", 1, "dateOfBirth", 2, "school", 3, "gender", 4), false);
        mvc.perform(post(job + "/validate").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.VALID").value(1)).andExpect(jsonPath("$.counts.WARNING").value(1))
                .andExpect(jsonPath("$.counts.DUPLICATE").value(2)).andExpect(jsonPath("$.counts.ERROR").value(1));
        mvc.perform(get(job + "/preview").param("status","WARNING").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].messages[0]").value("School not found: Missing School (link will be skipped)"));
        commit(job);
        commit(job);
        awaitComplete(job);
        mvc.perform(get(job).with(admin())).andExpect(jsonPath("$.created").value(2)).andExpect(jsonPath("$.skipped").value(2));
        assertEquals(Boolean.TRUE, db.queryForObject("""
                select s.school_id is null and c.created_by is not null and c.updated_by=c.created_by
                from students s join contacts c on c.id=s.contact_id where c.email='asha@example.com'
                """, Boolean.class));
        assertEquals(1, db.queryForObject("select count(*) from audit_logs where action='IMPORT' and entity_id=?",
                Integer.class, Long.parseLong(job.substring(job.lastIndexOf('/') + 1))));
        try (var workbook = download(mvc.perform(get(job + "/error-report").with(admin())).andReturn())) {
            assertEquals(4, workbook.getSheetAt(0).getPhysicalNumberOfRows());
        }
    }

    @Test
    void canOptInToCreateMissingSchoolAndValidatesSharedRules() throws Exception {
        String job = upload("students", "First Name,School,School City,DOB,Gender\n"
                + "Meera,Orchid School,Pune,2013-07-21,FEMALE\n"
                + "Bad gender,,,2013-07-21,INVALID\n"
                + "Future,,,2999-07-21,MALE\n");
        map(job, Map.of("firstName",0,"school",1,"schoolCity",2,"dateOfBirth",3,"gender",4), true);
        mvc.perform(post(job + "/validate").with(admin())).andExpect(status().isOk()).andExpect(jsonPath("$.counts.ERROR").value(2));
        commit(job);
        awaitComplete(job);
        assertEquals("Orchid School", db.queryForObject("""
                select school.display_name from students s join contacts c on c.id=s.contact_id
                join contacts school on school.id=s.school_id where c.display_name='Meera'
                """, String.class));
        String mentors = upload("mentors", "First Name,Email,Experience\nPriya,invalid,5\nRavi,ravi@example.com,-1\n,ok@example.com,4\n");
        mvc.perform(post(mentors + "/validate").with(admin())).andExpect(status().isOk()).andExpect(jsonPath("$.counts.ERROR").value(3));
        String schools = upload("schools", "Name,PIN\nBad PIN,12345\n");
        mvc.perform(post(schools + "/validate").with(admin())).andExpect(status().isOk()).andExpect(jsonPath("$.counts.ERROR").value(1));
    }

    @Test
    void exportsAllFilteredAndSelectedRowsAndNeutralizesText() throws Exception {
        long one = create("/api/v1/centres", Map.of("name", "=Example", "city", "Pune"));
        long two = create("/api/v1/centres", Map.of("name", "Example Centre", "city", "Mumbai"));
        try (var workbook = export(Map.of("type", "centres", "mode", "ALL", "columns", List.of("id","name")))) {
            assertEquals(3, workbook.getSheetAt(0).getPhysicalNumberOfRows());
            var cell = workbook.getSheetAt(0).getRow(1).getCell(1);
            assertEquals(CellType.STRING, cell.getCellType());
            assertEquals("'=Example", cell.getStringCellValue());
        }
        try (var workbook = export(Map.of("type","centres","mode","FILTERED","filters",Map.of("city","Pune")))) {
            assertEquals(2, workbook.getSheetAt(0).getPhysicalNumberOfRows());
        }
        try (var workbook = export(Map.of("type","centres","mode","SELECTED","ids",List.of(one,two),"excludeIds",List.of(one)))) {
            assertEquals(2, workbook.getSheetAt(0).getPhysicalNumberOfRows());
            assertEquals("Example Centre", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
        byte[] template = mvc.perform(get(EXPORTS + "/template/students").with(admin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            assertTrue(org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(workbook.getSheetAt(0).getRow(1).getCell(4)));
        }
        assertEquals(3, db.queryForObject("select count(*) from audit_logs where action='EXPORT'", Integer.class));
    }

    @Test
    void allTemplatesDownloadWithHeadersAndExactlyOneUsableExample() throws Exception {
        String token = json.readTree(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com\",\"password\":\"test-password-only\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("accessToken").asText();
        var client = java.net.http.HttpClient.newHttpClient();
        for (var type : TransferType.values()) {
            var response = client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                            "http://localhost:" + port + EXPORTS + "/template/" + type.key()))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    java.net.http.HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, response.statusCode());
            assertEquals("attachment; filename=" + type.key() + "-template.xlsx",
                    response.headers().firstValue("Content-Disposition").orElseThrow());
            assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    response.headers().firstValue("Content-Type").orElseThrow());
            assertEquals(response.body().length, response.headers().firstValueAsLong("Content-Length").orElseThrow());
            try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.body()))) {
                var sheet = workbook.getSheetAt(0);
                assertEquals(2, sheet.getPhysicalNumberOfRows());
                var header = sheet.getRow(0);
                assertEquals(type.fields().size(), header.getLastCellNum());
                for (int column = 0; column < type.fields().size(); column++) {
                    assertEquals(type.fields().get(column), header.getCell(column).getStringCellValue());
                }
                for (String field : type.required()) {
                    assertFalse(sheet.getRow(1).getCell(type.fields().indexOf(field)).getStringCellValue().isBlank());
                }
            }
        }
    }

    @Test
    void uploadsAnExcelSheetWithATitleAboveTheColumnHeaders() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Education leads");
            var header = sheet.createRow(1);
            header.createCell(0).setCellValue("Name");
            header.createCell(1).setCellValue("City");
            var row = sheet.createRow(2);
            row.createCell(0).setCellValue("Greenwood High School");
            row.createCell(1).setCellValue("Mumbai");
            workbook.write(bytes);
        }
        var file = new MockMultipartFile("file", "leads.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes.toByteArray());
        mvc.perform(multipart(IMPORTS).file(file).param("type", "schools").with(admin()))
                .andExpect(status().isBadRequest());
        String response = mvc.perform(multipart(IMPORTS).file(file).param("type", "schools")
                        .param("headerRow", "2").with(admin()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String job = IMPORTS + "/" + json.readTree(response).get("id").asLong();
        mvc.perform(get(job + "/columns").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.headers[1]").value("City"));
        mvc.perform(get(job + "/preview").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rowNumber").value(3));
    }

    @Test
    void viewerCannotImportOrExport() throws Exception {
        var viewer = user("viewer@example.com").roles("VIEWER");
        mvc.perform(multipart(IMPORTS).file(testFile("Name\nCentre\n")).param("type", "centres").with(viewer))
                .andExpect(status().isForbidden());
        mvc.perform(post(EXPORTS).with(viewer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"students\",\"mode\":\"ALL\"}")).andExpect(status().isForbidden());
    }

    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor admin() {
        return user("admin@example.com").roles("ADMIN");
    }

    private long create(String endpoint, Map<String, Object> data) throws Exception {
        var response = mvc.perform(post(endpoint).with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(data))).andExpect(status().isCreated()).andReturn();
        return json.readTree(response.getResponse().getContentAsString()).get("id").asLong();
    }

    private String upload(String type, String csv) throws Exception {
        var response = mvc.perform(multipart(IMPORTS).file(testFile(csv)).param("type", type).with(admin()))
                .andExpect(status().isCreated()).andReturn();
        return IMPORTS + "/" + json.readTree(response.getResponse().getContentAsString()).get("id").asLong();
    }

    private static MockMultipartFile testFile(String csv) {
        return new MockMultipartFile("file", "sample.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }

    private void map(String job, Map<String, Integer> fields, boolean create) throws Exception {
        mvc.perform(put(job + "/mapping").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("mapping", fields, "createMissing", create)))).andExpect(status().isOk());
    }

    private void commit(String job) throws Exception {
        mvc.perform(post(job + "/commit").with(admin())).andExpect(status().isAccepted());
    }

    private void awaitComplete(String job) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            var response = mvc.perform(get(job).with(admin())).andExpect(status().isOk()).andReturn();
            if (json.readTree(response.getResponse().getContentAsString()).get("status").asText().equals("COMPLETE")) return;
            Thread.sleep(100);
        }
        fail("Import did not finish");
    }

    private XSSFWorkbook export(Map<String, Object> body) throws Exception {
        return download(mvc.perform(post(EXPORTS).with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))).andReturn());
    }

    private XSSFWorkbook download(MvcResult async) throws Exception {
        assertTrue(async.getRequest().isAsyncStarted());
        byte[] result = mvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return new XSSFWorkbook(new ByteArrayInputStream(result));
    }
}
