package com.makebot.crm.emailaccount;

import com.makebot.crm.gmail.GmailAuthorization;
import com.makebot.crm.gmail.GmailConfig;
import com.makebot.crm.gmail.OAuthState;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/email-accounts")
public class EmailAccountController {
    public record ConnectResponse(URI authUrl) {}
    public record TestSendRequest(@Email @Size(min = 1, max = 254) String to) {}
    private final EmailAccountService accounts;
    private final GmailAuthorization authorization;
    private final GmailConfig config;
    private final OAuthState state;
    private final EmailProvider provider;

    EmailAccountController(EmailAccountService accounts, GmailAuthorization authorization, GmailConfig config,
                           OAuthState state, EmailProvider provider) {
        this.accounts = accounts;
        this.authorization = authorization;
        this.config = config;
        this.state = state;
        this.provider = provider;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public List<EmailAccountRepository.View> list() { return accounts.list(); }

    @GetMapping("/gmail/connect")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ConnectResponse> connect(Authentication actor) {
        config.requireConfigured();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ConnectResponse(authorization.connect(accounts.admin(actor).getId())));
    }

    @GetMapping("/gmail/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String state,
                                         @RequestParam(required = false) String code,
                                         @RequestParam(required = false) String error,
                                         HttpServletRequest request) {
        config.requireConfigured();
        String query;
        try {
            var verified = this.state.consume(state);
            var actor = accounts.admin(verified.userId());
            if (error != null || code == null || code.isBlank() || code.length() > 4096) {
                return redirect("result=error&reason=cancelled");
            }
            accounts.connect(actor, provider.exchange(code, verified.verifier(), verified.nonce()), request);
            query = "result=connected";
        } catch (AccessDeniedException ex) {
            query = "result=error&reason=permission";
        } catch (EmailAccountException ex) {
            query = "result=error&reason=" + ("INVALID_STATE".equals(ex.code()) ? "invalid-state" : "google");
        }
        return redirect(query);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(@PathVariable long id, Authentication actor, HttpServletRequest request) {
        accounts.disconnect(id, actor, request);
    }

    @PostMapping("/{id}/test-send")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void testSend(@PathVariable long id, @Valid @RequestBody(required = false) TestSendRequest body,
                         Authentication actor, HttpServletRequest request) {
        accounts.sendTest(id, body == null ? null : body.to(), actor, request);
    }

    private ResponseEntity<Void> redirect(String query) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(config.result(query))
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer").build();
    }
}
