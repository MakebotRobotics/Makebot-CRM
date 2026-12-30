package com.makebot.crm.gmail;

import java.net.URI;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GmailAuthorization {
    private final GmailConfig config;
    private final OAuthState state;

    public GmailAuthorization(GmailConfig config, OAuthState state) {
        this.config = config;
        this.state = state;
    }

    public URI connect(long userId) {
        config.requireConfigured();
        var issued = state.issue(userId);
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", config.clientId)
                .queryParam("redirect_uri", config.redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", String.join(" ", GmailProvider.SCOPES))
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", issued.value())
                .queryParam("nonce", issued.nonce())
                .queryParam("code_challenge", issued.challenge())
                .queryParam("code_challenge_method", "S256")
                .build().encode().toUri();
    }
}
