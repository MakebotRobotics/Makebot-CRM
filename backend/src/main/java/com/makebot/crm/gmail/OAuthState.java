package com.makebot.crm.gmail;

import com.makebot.crm.emailaccount.EmailAccountException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public final class OAuthState {
    private static final String PREFIX = "gmail.oauth.used.";
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Base64.Encoder ENCODE = Base64.getUrlEncoder().withoutPadding();
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;
    private final TokenCrypto crypto;
    private final JdbcTemplate db;
    private final Clock clock;

    @Autowired
    public OAuthState(@Value("${JWT_SECRET}") String secret, TokenCrypto crypto, JdbcTemplate db) {
        this(secret, crypto, db, Clock.systemUTC());
    }

    OAuthState(String secret, TokenCrypto crypto, JdbcTemplate db, Clock clock) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.crypto = crypto;
        this.db = db;
        this.clock = clock;
    }

    public record Issued(String value, String challenge, String nonce) {
        @Override public String toString() { return "OAuth state (redacted)"; }
    }
    public record Verified(long userId, String nonce, String verifier) {
        @Override public String toString() { return "Verified OAuth state (redacted)"; }
    }

    public Issued issue(long userId) {
        String nonce = randomValue();
        String verifier = randomValue();
        String content = userId + ":" + clock.instant().plus(TTL).getEpochSecond() + ":" + nonce + ":" + verifier;
        // Keep the PKCE verifier private even though the signed state travels through the browser.
        String payload = ENCODE.encodeToString(crypto.encrypt(content).getBytes(StandardCharsets.US_ASCII));
        return new Issued(payload + "." + ENCODE.encodeToString(sign(payload)), challenge(verifier), nonce);
    }

    public Verified consume(String state) {
        Verified verified;
        try {
            if (state == null || state.length() > 1024) throw invalidState();
            String[] parts = state.split("\\.", -1);
            if (parts.length != 2 || !MessageDigest.isEqual(sign(parts[0]), Base64.getUrlDecoder().decode(parts[1]))) {
                throw invalidState();
            }
            String[] fields = crypto.decrypt(new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.US_ASCII))
                    .split(":", -1);
            if (fields.length != 4 || !Instant.ofEpochSecond(Long.parseLong(fields[1])).isAfter(clock.instant())) {
                throw invalidState();
            }
            verified = new Verified(Long.parseLong(fields[0]), fields[2], fields[3]);
        } catch (IllegalArgumentException ex) {
            throw invalidState();
        }
        // Store only the random nonce marker. INSERT is atomic across callbacks and app instances.
        db.update("delete from app_settings where setting_key like 'gmail.oauth.used.%' and updated_at < now() - interval '20 minutes'");
        if (db.update("""
                insert into app_settings(setting_key, setting_value) values (?, 'used')
                on conflict (setting_key) do nothing
                """, PREFIX + verified.nonce()) != 1) throw invalidState();
        return verified;
    }

    private String randomValue() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return ENCODE.encodeToString(bytes);
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(("makebot:gmail:state:v1:" + payload).getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("OAuth state signing unavailable");
        }
    }

    private static String challenge(String verifier) {
        try {
            return ENCODE.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PKCE unavailable");
        }
    }

    private static EmailAccountException invalidState() {
        return new EmailAccountException(HttpStatus.BAD_REQUEST, "INVALID_STATE",
                "The Gmail connection link is invalid, expired, or already used. Start again.");
    }
}
