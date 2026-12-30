package com.makebot.crm.gmail;

import com.fasterxml.jackson.databind.JsonNode;
import com.makebot.crm.emailaccount.EmailAccountException;
import com.makebot.crm.emailaccount.EmailProvider;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class GmailProvider implements EmailProvider {
    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";
    static final List<String> SCOPES = List.of("openid", "email", "https://www.googleapis.com/auth/gmail.send");
    private final GmailConfig config;
    private final GoogleHttp http;
    private final GoogleIdentity identity;

    GmailProvider(GmailConfig config, GoogleHttp http, GoogleIdentity identity) {
        this.config = config;
        this.http = http;
        this.identity = identity;
    }

    @Override
    public Connection exchange(String code, String verifier, String nonce) {
        var reply = http.form(TOKEN_URL, Map.of(
                "client_id", config.clientId, "client_secret", config.clientSecret,
                "redirect_uri", config.redirectUri.toString(), "grant_type", "authorization_code",
                "code", code, "code_verifier", verifier));
        var who = identity.verify(required(reply, "id_token"), nonce);
        var tokens = tokens(reply);
        if (tokens.refreshToken() == null) {
            throw new EmailAccountException(HttpStatus.BAD_GATEWAY, "GMAIL_NO_REFRESH_TOKEN",
                    "Google did not provide offline access. Connect Gmail again.");
        }
        String scopes = reply.path("scope").asText(String.join(" ", SCOPES));
        if (!Arrays.asList(scopes.split("\\s+")).contains(SCOPES.getLast())) {
            throw new EmailAccountException(HttpStatus.FORBIDDEN, "GMAIL_PERMISSION_DENIED",
                    "Allow Gmail sending when connecting the account.");
        }
        return new Connection(who.email(), who.name(), scopes, tokens);
    }

    @Override
    public Tokens refresh(String refreshToken) {
        return tokens(http.form(TOKEN_URL, Map.of(
                "client_id", config.clientId, "client_secret", config.clientSecret,
                "grant_type", "refresh_token", "refresh_token", refreshToken)));
    }

    @Override
    public void revoke(String token) {
        http.form(REVOKE_URL, Map.of("token", token));
    }

    @Override
    public void send(String accessToken, byte[] mime) {
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(mime);
        http.json(SEND_URL, "{\"raw\":\"" + raw + "\"}", accessToken);
    }

    private static Tokens tokens(JsonNode reply) {
        String access = required(reply, "access_token");
        long expiresIn = reply.path("expires_in").asLong();
        if (expiresIn <= 0 || expiresIn > 86400) throw GoogleHttp.unavailable();
        String refresh = reply.path("refresh_token").asText("");
        return new Tokens(refresh.isBlank() ? null : refresh, access, Instant.now().plusSeconds(expiresIn));
    }

    private static String required(JsonNode reply, String field) {
        String value = reply.path(field).asText("");
        if (value.isBlank()) throw GoogleHttp.unavailable();
        return value;
    }
}
