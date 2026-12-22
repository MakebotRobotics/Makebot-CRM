package com.makebot.crm.auth;

import com.makebot.crm.security.JwtService;
import com.makebot.crm.user.*;
import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.*;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users; private final RefreshTokenRepository tokens; private final AuthenticationManager auth;
    private final PasswordEncoder encoder; private final JwtService jwt; private final SecureRandom random = new SecureRandom();
    public AuthService(UserRepository users, RefreshTokenRepository tokens, AuthenticationManager auth, PasswordEncoder encoder, JwtService jwt) {
        this.users = users; this.tokens = tokens; this.auth = auth; this.encoder = encoder; this.jwt = jwt;
    }
    @Transactional public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request, HttpServletRequest http, HttpServletResponse response) {
        auth.authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        User user = users.findByEmailIgnoreCase(request.email()).orElseThrow(); user.setLastLoginAt(Instant.now());
        issueRefresh(user, http, response); return new AuthDtos.LoginResponse(jwt.create(user), view(user));
    }
    @Transactional public AuthDtos.LoginResponse refresh(HttpServletRequest http, HttpServletResponse response) {
        String raw = readCookie(http); if (raw == null) throw new BadCredentialsException("Refresh token is missing");
        RefreshToken old = tokens.findByTokenHash(hash(raw)).filter(t -> t.getRevokedAt() == null && t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new BadCredentialsException("Refresh token is invalid or expired"));
        RefreshToken replacement = issueRefresh(old.getUser(), http, response);
        old.revoke(replacement); return new AuthDtos.LoginResponse(jwt.create(old.getUser()), view(old.getUser()));
    }
    @Transactional public void logout(HttpServletRequest request, HttpServletResponse response) {
        String raw = readCookie(request); if (raw != null) tokens.findByTokenHash(hash(raw)).ifPresent(t -> t.revoke(null));
        response.addHeader("Set-Cookie", clearCookie().toString());
    }
    private RefreshToken issueRefresh(User user, HttpServletRequest req, HttpServletResponse res) {
        byte[] bytes = new byte[48]; random.nextBytes(bytes); String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = tokens.save(new RefreshToken(user, hash(raw), Instant.now().plusSeconds(30L * 24 * 3600), req.getHeader("User-Agent"), req.getRemoteAddr()));
        res.addHeader("Set-Cookie", cookie(raw).toString());
        return token;
    }
    private String readCookie(HttpServletRequest r) { if (r.getCookies() == null) return null; for (Cookie c : r.getCookies()) if ("refresh_token".equals(c.getName())) return c.getValue(); return null; }
    private ResponseCookie cookie(String v) { return ResponseCookie.from("refresh_token", v).httpOnly(true).secure(false).sameSite("Lax").path("/api/v1/auth").maxAge(30L * 24 * 3600).build(); }
    private ResponseCookie clearCookie() { return ResponseCookie.from("refresh_token", "").httpOnly(true).sameSite("Lax").path("/api/v1/auth").maxAge(0).build(); }
    public static String hash(String value) { try { return toHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch (Exception e) { throw new IllegalStateException(e); } }
    private static String toHex(byte[] bytes) { StringBuilder b = new StringBuilder(); for (byte x : bytes) b.append(String.format("%02x", x)); return b.toString(); }
    public static AuthDtos.UserResponse view(User u) { return new AuthDtos.UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.isEnabled()); }
}
