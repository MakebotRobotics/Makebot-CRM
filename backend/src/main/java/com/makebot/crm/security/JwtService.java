package com.makebot.crm.security;

import com.makebot.crm.user.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final Key key;
    private final long minutes;
    public JwtService(@Value("${JWT_SECRET}") String secret, @Value("${app.jwt.access-minutes:15}") long minutes) {
        if (secret.length() < 32) throw new IllegalArgumentException("JWT_SECRET must be at least 32 characters");
        key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); this.minutes = minutes;
    }
    public String create(User user) {
        Instant now = Instant.now();
        return Jwts.builder().subject(user.getEmail()).claim("role", user.getRole().name()).claim("userId", user.getId())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(minutes * 60))).signWith(key).compact();
    }
    public String subject(String token) { return parser().parseSignedClaims(token).getPayload().getSubject(); }
    public boolean valid(String token) { try { parser().parseSignedClaims(token); return true; } catch (JwtException | IllegalArgumentException e) { return false; } }
    private JwtParser parser() { return Jwts.parser().verifyWith((javax.crypto.SecretKey) key).build(); }
}
