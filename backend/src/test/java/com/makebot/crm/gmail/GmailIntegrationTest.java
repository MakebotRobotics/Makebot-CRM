package com.makebot.crm.gmail;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.emailaccount.EmailAccountException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = {
        "JWT_SECRET=integration-test-jwt-secret-with-at-least-32-characters",
        "APP_ADMIN_EMAIL=admin@example.com", "APP_ADMIN_PASSWORD=test-password-only", "APP_ADMIN_NAME=Test Admin",
        "GOOGLE_CLIENT_ID=example-client.apps.googleusercontent.com", "GOOGLE_CLIENT_SECRET=mock-google-secret",
        "GOOGLE_REDIRECT_URI=http://localhost:8080/api/v1/email-accounts/gmail/callback",
        "APP_FRONTEND_URL=http://localhost:4200"
})
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class GmailIntegrationTest {
    private static final String API = "/api/v1/email-accounts";
    private static final String CALLBACK = API + "/gmail/callback";
    private static final String SETTINGS = "http://localhost:4200/settings/email";
    private static final String CODE = "mock-authorization-code";
    private static final String REFRESH = "mock-refresh-secret-value";
    private static final String ACCESS = "mock-access-secret-value";
    private static final String ID_TOKEN = "mock-id-token-value";
    private static final String EMAIL = "sender@example.com";

    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("makebot_gmail_tests");
    static { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC")); }

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("APP_TOKEN_ENC_KEY", () -> GmailPrimitivesTest.ENCRYPTION_KEY);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired TokenCrypto crypto;
    @MockitoBean GoogleHttp google;
    @MockitoBean GoogleIdentity identity;

    @BeforeEach
    void cleanTestDatabase() {
        db.update("delete from email_accounts");
        db.update("delete from app_settings where setting_key like 'gmail.oauth.used.%'");
    }

    @Test
    void connectUrlHasOnlyRequestedScopesAndNoSecret() throws Exception {
        var parts = connect();
        assertEquals(Set.copyOf(GmailProvider.SCOPES), Set.of(parts.get("scope").split(" ")));
        assertEquals("S256", parts.get("code_challenge_method"));
        assertEquals(43, parts.get("code_challenge").length());
        assertEquals("offline", parts.get("access_type"));
        assertEquals("consent", parts.get("prompt"));
        assertEquals("code", parts.get("response_type"));
        assertFalse(parts.containsKey("client_secret"));
        assertFalse(parts.containsKey("code_verifier"));
        assertTrue(parts.values().stream().noneMatch(value -> value.contains("mock-google-secret")));
    }

    @Test
    void rejectsBadStateWithoutExchangeOrStorage() throws Exception {
        mvc.perform(get(CALLBACK).param("state", "bad").param("code", CODE))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(SETTINGS + "?result=error&reason=invalid-state"));
        assertEquals(0, db.queryForObject("select count(*) from email_accounts", Integer.class));
        verifyNoInteractions(google, identity);
    }

    @Test
    void connectsOncePerStateReconnectsInPlaceAndNeverDisclosesTokens(CapturedOutput output) throws Exception {
        var state = connect();
        complete(state);
        long id = accountId();
        mvc.perform(get(CALLBACK).param("state", state.get("state")).param("code", CODE))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(SETTINGS + "?result=error&reason=invalid-state"));
        verify(google, times(1)).form(eq(GmailProvider.TOKEN_URL), anyMap());
        complete(connect());
        assertEquals(id, accountId());
        String encrypted = db.queryForObject("select refresh_token_enc from email_accounts where id=?", String.class, id);
        assertNotEquals(REFRESH, encrypted);
        assertEquals(REFRESH, crypto.decrypt(encrypted));

        var response = mvc.perform(get(API).with(user("staff@example.com").roles("STAFF")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].emailAddress").value(EMAIL))
                .andExpect(jsonPath("$[0].status").value("CONNECTED"))
                .andExpect(jsonPath("$[0].refreshToken").doesNotExist()).andReturn().getResponse();
        for (String sensitive : Set.of(REFRESH, ACCESS, ID_TOKEN, CODE, "mock-google-secret")) {
            assertFalse(response.getContentAsString().contains(sensitive));
            assertFalse(output.getAll().contains(sensitive));
        }
        assertEquals(2, auditCount(id, "CONNECT"));
    }

    @Test
    void revokesBestEffortAndWipesBothTokens() throws Exception {
        complete(connect());
        long id = accountId();
        when(google.form(eq(GmailProvider.REVOKE_URL), anyMap())).thenThrow(GoogleHttp.unavailable());
        mvc.perform(delete(API + "/" + id).with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isNoContent());
        verify(google).form(GmailProvider.REVOKE_URL, Map.of("token", REFRESH));
        assertEquals(Boolean.TRUE, db.queryForObject("""
                select status='REVOKED' and refresh_token_enc is null and access_token_enc is null
                    and access_token_expires_at is null and disconnected_at is not null from email_accounts where id=?
                """, Boolean.class, id));
        assertEquals(1, auditCount(id, "DISCONNECT"));
    }

    @Test
    void refreshesExpiringTokenAndSendsOneRealMimePayloadToDefaultRecipient() throws Exception {
        complete(connect());
        long id = accountId();
        db.update("update email_accounts set access_token_expires_at=now() + interval '10 seconds' where id=?", id);
        when(google.form(eq(GmailProvider.TOKEN_URL), argThat(form -> "refresh_token".equals(form.get("grant_type")))))
                .thenReturn(mapper.createObjectNode().put("access_token", "refreshed-access").put("expires_in", 3600));
        var raw = org.mockito.ArgumentCaptor.forClass(String.class);
        mvc.perform(post(API + "/" + id + "/test-send").with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNoContent());
        verify(google).json(eq(GmailProvider.SEND_URL), raw.capture(), eq("refreshed-access"));
        var bytes = Base64.getUrlDecoder().decode(mapper.readTree(raw.getValue()).get("raw").asText());
        var mime = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes));
        assertEquals("admin@example.com", mime.getAllRecipients()[0].toString());
        assertEquals(1, mime.getAllRecipients().length);
        assertEquals(1, auditCount(id, "TEST_SEND"));
    }

    @Test
    void invalidGrantPersistsReconnectStatus() throws Exception {
        complete(connect());
        long id = accountId();
        db.update("update email_accounts set access_token_expires_at=now() where id=?", id);
        when(google.form(eq(GmailProvider.TOKEN_URL), argThat(form -> "refresh_token".equals(form.get("grant_type")))))
                .thenThrow(new EmailAccountException(HttpStatus.CONFLICT, "GMAIL_RECONNECT", "Reconnect Gmail"));
        mvc.perform(post(API + "/" + id + "/test-send").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Reconnect Gmail"));
        assertEquals("ERROR", db.queryForObject("select status from email_accounts where id=?", String.class, id));
        assertEquals("Reconnect Gmail", db.queryForObject("select last_error from email_accounts where id=?", String.class, id));
        verify(google, never()).json(anyString(), anyString(), anyString());
    }

    @Test
    void nonAdminsCannotWriteAndViewerCannotList() throws Exception {
        for (String role : Set.of("STAFF", "VIEWER")) {
            var actor = user("reader@example.com").roles(role);
            mvc.perform(get(API + "/gmail/connect").with(actor)).andExpect(status().isForbidden());
            mvc.perform(delete(API + "/123").with(actor)).andExpect(status().isForbidden());
            mvc.perform(post(API + "/123/test-send").with(actor)).andExpect(status().isForbidden());
        }
        mvc.perform(get(API).with(user("viewer@example.com").roles("VIEWER"))).andExpect(status().isForbidden());
        verifyNoInteractions(google, identity);
    }

    private Map<String, String> connect() throws Exception {
        String json = mvc.perform(get(API + "/gmail/connect").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        URI uri = URI.create(mapper.readTree(json).get("authUrl").asText());
        assertEquals("accounts.google.com", uri.getHost());
        return java.util.Arrays.stream(uri.getRawQuery().split("&")).map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
    }

    private void complete(Map<String, String> state) throws Exception {
        when(google.form(eq(GmailProvider.TOKEN_URL), argThat(form -> "authorization_code".equals(form.get("grant_type")))))
                .thenReturn(mapper.createObjectNode().put("access_token", ACCESS).put("refresh_token", REFRESH)
                        .put("id_token", ID_TOKEN).put("expires_in", 3600));
        when(identity.verify(ID_TOKEN, state.get("nonce"))).thenReturn(new GoogleIdentity.Identity(EMAIL, "Test Sender"));
        mvc.perform(get(CALLBACK).param("state", state.get("state")).param("code", CODE))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl(SETTINGS + "?result=connected"));
    }

    private long accountId() {
        return db.queryForObject("select id from email_accounts", Long.class);
    }

    private int auditCount(long id, String action) {
        return db.queryForObject("select count(*) from audit_logs where entity_type='EMAIL_ACCOUNT' and entity_id=? and action=?",
                Integer.class, id, action);
    }
}
