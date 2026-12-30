package com.makebot.crm.gmail;

import com.makebot.crm.emailaccount.EmailAccountException;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public final class GmailConfig {
    final String clientId;
    final String clientSecret;
    final URI redirectUri;
    private final URI frontend;
    private final TokenCrypto crypto;

    public GmailConfig(@Value("${GOOGLE_CLIENT_ID:}") String clientId,
                       @Value("${GOOGLE_CLIENT_SECRET:}") String clientSecret,
                       @Value("${GOOGLE_REDIRECT_URI:}") String redirectUri,
                       @Value("${APP_FRONTEND_URL:}") String frontend,
                       TokenCrypto crypto) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = safeUrl(redirectUri, false);
        this.frontend = safeUrl(frontend, true);
        this.crypto = crypto;
    }

    public void requireConfigured() {
        if (clientId.isBlank() || clientSecret.isBlank() || !crypto.available()
                || redirectUri == null || frontend == null) {
            throw new EmailAccountException(HttpStatus.CONFLICT, "GMAIL_NOT_CONFIGURED",
                    "Gmail is not configured. Ask an administrator to set the Gmail environment variables.");
        }
    }

    public URI result(String query) {
        requireConfigured();
        return frontend.resolve("/settings/email?" + query);
    }

    private static URI safeUrl(String value, boolean originOnly) {
        try {
            URI uri = URI.create(value);
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null || uri.getQuery() != null) {
                return null;
            }
            boolean local = "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !(local && "http".equalsIgnoreCase(uri.getScheme()))) {
                return null;
            }
            if (originOnly && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) return null;
            return uri;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
