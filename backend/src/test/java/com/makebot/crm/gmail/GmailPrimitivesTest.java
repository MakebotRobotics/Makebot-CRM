package com.makebot.crm.gmail;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.makebot.crm.emailaccount.EmailAccountException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class GmailPrimitivesTest {
    private static final String SECRET = "unit-test-signing-key-with-enough-bytes";
    static final String ENCRYPTION_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private final TokenCrypto crypto = new TokenCrypto(ENCRYPTION_KEY);

    @Test
    void encryptsWithFreshIvAndRejectsTampering() {
        String first = crypto.encrypt("dummy refresh token");
        assertNotEquals(first, crypto.encrypt("dummy refresh token"));
        assertEquals("dummy refresh token", crypto.decrypt(first));
        byte[] bytes = Base64.getDecoder().decode(first);
        bytes[bytes.length - 1] ^= 1;
        assertThrows(IllegalArgumentException.class, () -> crypto.decrypt(Base64.getEncoder().encodeToString(bytes)));
    }

    @Test
    void signsStateAndRejectsTamperingAndExpiryBeforeWriting() throws Exception {
        var db = mock(JdbcTemplate.class);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var state = new OAuthState(SECRET, crypto, db, Clock.fixed(now, ZoneOffset.UTC));
        var issued = state.issue(42);
        int point = issued.value().indexOf('.') + 1;
        char replaced = issued.value().charAt(point) == 'A' ? 'B' : 'A';
        String tampered = issued.value().substring(0, point) + replaced + issued.value().substring(point + 1);
        assertThrows(EmailAccountException.class, () -> state.consume(tampered));
        var expired = new OAuthState(SECRET, crypto, db, Clock.fixed(now.plus(Duration.ofMinutes(10)), ZoneOffset.UTC));
        assertThrows(EmailAccountException.class, () -> expired.consume(issued.value()));
        verifyNoInteractions(db);

        when(db.update(anyString(), anyString())).thenReturn(1);
        var verified = state.consume(issued.value());
        assertEquals(42L, verified.userId());
        assertEquals(issued.nonce(), verified.nonce());
        assertFalse(issued.value().contains(verified.verifier()));
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(verified.verifier().getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals(issued.challenge(), Base64.getUrlEncoder().withoutPadding().encodeToString(hash));
    }

    @Test
    void missingOrInvalidConfigIsDisabled() {
        var config = new GmailConfig("", "", "", "", new TokenCrypto("not a key"));
        var error = assertThrows(EmailAccountException.class, config::requireConfigured);
        assertEquals(409, error.status().value());
        assertEquals("GMAIL_NOT_CONFIGURED", error.code());
    }

    @Test
    void buildsMarathiSubjectAndTwoUtf8AlternativesForExactlyOneRecipient() throws Exception {
        String subject = "मेकबॉट चाचणी ईमेल";
        var bytes = TestMessage.build("sender@example.com", "recipient@example.com", subject,
                "चाचणी", "<p>चाचणी</p>");
        var message = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes));
        assertEquals(subject, message.getSubject());
        assertTrue(message.getHeader("Subject", null).startsWith("=?UTF-8?"));
        assertEquals("sender@example.com", message.getFrom()[0].toString());
        assertEquals(1, message.getAllRecipients().length);
        var parts = assertInstanceOf(MimeMultipart.class, message.getContent());
        assertTrue(message.isMimeType("multipart/alternative"));
        assertEquals(2, parts.getCount());
        assertTrue(parts.getBodyPart(0).isMimeType("text/plain"));
        assertTrue(parts.getBodyPart(1).isMimeType("text/html"));
        assertEquals("चाचणी", ((String) parts.getBodyPart(0).getContent()).trim());
        assertTrue(((String) parts.getBodyPart(1).getContent()).contains("<p>चाचणी</p>"));
        assertThrows(IllegalArgumentException.class, () -> TestMessage.build("sender@example.com",
                "a@example.com,b@example.com", subject, "Text", "<p>Text</p>"));
    }
}
