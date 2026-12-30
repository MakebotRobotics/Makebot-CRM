package com.makebot.crm.emailaccount;

import java.time.Instant;

public interface EmailProvider {
    record Tokens(String refreshToken, String accessToken, Instant expiresAt) {
        @Override public String toString() { return "Provider tokens (redacted)"; }
    }
    record Connection(String email, String displayName, String scopes, Tokens tokens) {
        @Override public String toString() { return "Provider connection (redacted)"; }
    }

    Connection exchange(String code, String verifier, String nonce);
    Tokens refresh(String refreshToken);
    void revoke(String token);
    void send(String accessToken, byte[] mime);
}
