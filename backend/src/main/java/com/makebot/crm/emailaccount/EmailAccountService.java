package com.makebot.crm.emailaccount;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.gmail.GmailConfig;
import com.makebot.crm.gmail.TestMessage;
import com.makebot.crm.gmail.TokenCrypto;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.User;
import com.makebot.crm.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class EmailAccountService {
    private final EmailAccountRepository accounts;
    private final EmailProvider provider;
    private final TokenCrypto crypto;
    private final GmailConfig config;
    private final UserRepository users;
    private final AuditService audit;

    EmailAccountService(EmailAccountRepository accounts, EmailProvider provider, TokenCrypto crypto,
                        GmailConfig config, UserRepository users, AuditService audit) {
        this.accounts = accounts;
        this.provider = provider;
        this.crypto = crypto;
        this.config = config;
        this.users = users;
        this.audit = audit;
    }

    List<EmailAccountRepository.View> list() {
        config.requireConfigured();
        return accounts.list();
    }

    User admin(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName()).filter(EmailAccountService::administrator)
                .orElseThrow(() -> new AccessDeniedException("Administrator required"));
    }

    User admin(long id) {
        return users.findById(id).filter(EmailAccountService::administrator)
                .orElseThrow(() -> new AccessDeniedException("Administrator required"));
    }

    private static boolean administrator(User user) {
        return user.isEnabled() && user.getRole() == Role.ADMIN;
    }

    @Transactional
    public void connect(User actor, EmailProvider.Connection connection, HttpServletRequest request) {
        var tokens = connection.tokens();
        String name = connection.displayName();
        long id = accounts.connect(connection.email(), name == null ? null : name.substring(0, Math.min(150, name.length())),
                crypto.encrypt(tokens.refreshToken()), crypto.encrypt(tokens.accessToken()),
                tokens.expiresAt(), connection.scopes(), actor.getId());
        audit.record("CONNECT", "EMAIL_ACCOUNT", id, null, Map.of("status", "CONNECTED"),
                UsernamePasswordAuthenticationToken.authenticated(actor.getEmail(), null, List.of()), request);
    }

    @Transactional
    public void disconnect(long id, Authentication actor, HttpServletRequest request) {
        config.requireConfigured();
        var account = accounts.lock(id);
        if ("REVOKED".equals(account.status())) return;
        String encrypted = account.refresh() == null ? account.access() : account.refresh();
        if (encrypted != null) {
            try {
                provider.revoke(crypto.decrypt(encrypted));
            } catch (EmailAccountException | IllegalArgumentException ignored) {
                // Revocation at Google is best effort. Always wipe the local copies.
            }
        }
        accounts.revoke(id);
        audit.record("DISCONNECT", "EMAIL_ACCOUNT", id, null, Map.of("status", "REVOKED"), actor, request);
    }

    @Transactional(noRollbackFor = EmailAccountException.class)
    public void sendTest(long id, String to, Authentication actor, HttpServletRequest request) {
        config.requireConfigured();
        String recipient = to == null ? admin(actor).getEmail() : to;
        var account = accounts.lock(id);
        if (!"CONNECTED".equals(account.status())) throw reconnect();
        byte[] message = TestMessage.build(account.email(), recipient, "Makebot CRM — चाचणी ईमेल",
                "Your Gmail account is connected to Makebot CRM.",
                "<p>Your Gmail account is connected to <strong>Makebot CRM</strong>.</p>");
        try {
            provider.send(access(account), message);
        } catch (EmailAccountException ex) {
            if ("GMAIL_RECONNECT".equals(ex.code())) accounts.requireReconnect(id);
            throw ex;
        }
        audit.record("TEST_SEND", "EMAIL_ACCOUNT", id, null, Map.of("to", recipient), actor, request);
    }

    private String access(EmailAccountRepository.Locked account) {
        try {
            if (account.access() != null && account.expiresAt() != null
                    && account.expiresAt().isAfter(Instant.now().plusSeconds(60))) {
                return crypto.decrypt(account.access());
            }
            if (account.refresh() == null) throw reconnect();
            var refreshed = provider.refresh(crypto.decrypt(account.refresh()));
            accounts.refreshed(account.id(),
                    refreshed.refreshToken() == null ? null : crypto.encrypt(refreshed.refreshToken()),
                    crypto.encrypt(refreshed.accessToken()), refreshed.expiresAt());
            return refreshed.accessToken();
        } catch (IllegalArgumentException ex) {
            throw reconnect();
        }
    }

    private static EmailAccountException reconnect() {
        return new EmailAccountException(HttpStatus.CONFLICT, "GMAIL_RECONNECT", "Reconnect Gmail");
    }
}
