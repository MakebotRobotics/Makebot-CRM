package com.makebot.crm.gmail;

import com.makebot.crm.emailaccount.EmailAccountException;
import java.time.Duration;
import java.util.Set;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
class GoogleIdentity {
    record Identity(String email, String name) {}

    private final GmailConfig config;
    private final NimbusJwtDecoder decoder;

    GoogleIdentity(GmailConfig config, RestTemplateBuilder builder) {
        this.config = config;
        decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .restOperations(builder.connectTimeout(Duration.ofSeconds(5)).readTimeout(Duration.ofSeconds(10)).build())
                .build();
    }

    Identity verify(String idToken, String nonce) {
        try {
            Jwt jwt = decoder.decode(idToken);
            String issuer = jwt.getClaimAsString("iss");
            var audience = jwt.getAudience();
            String presenter = jwt.getClaimAsString("azp");
            if (issuer == null || !Set.of("accounts.google.com", "https://accounts.google.com").contains(issuer)
                    || audience == null || !audience.contains(config.clientId)
                    || ((audience.size() > 1 || presenter != null) && !config.clientId.equals(presenter))
                    || jwt.getExpiresAt() == null || !nonce.equals(jwt.getClaimAsString("nonce"))
                    || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
                throw invalidIdentity();
            }
            String email = jwt.getClaimAsString("email");
            if (email == null || email.length() > 255 || !TestMessage.validAddress(email)) throw invalidIdentity();
            return new Identity(email, jwt.getClaimAsString("name"));
        } catch (JwtException | IllegalArgumentException ex) {
            throw invalidIdentity();
        }
    }

    private static EmailAccountException invalidIdentity() {
        return new EmailAccountException(HttpStatus.BAD_GATEWAY, "GMAIL_IDENTITY",
                "Google did not return a verified account email.");
    }
}
