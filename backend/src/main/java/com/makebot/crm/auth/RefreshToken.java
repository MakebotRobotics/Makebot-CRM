package com.makebot.crm.auth;

import com.makebot.crm.user.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name = "refresh_tokens")
public class RefreshToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") private User user;
    @Column(name = "token_hash", nullable = false, length = 64) private String tokenHash;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "revoked_at") private Instant revokedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "replaced_by") private RefreshToken replacedBy;
    @Column(name = "user_agent") private String userAgent;
    @Column(name = "ip_address") private String ipAddress;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false) private Instant createdAt;
    protected RefreshToken() {}
    public RefreshToken(User user, String tokenHash, Instant expiresAt, String userAgent, String ipAddress) {
        this.user = user; this.tokenHash = tokenHash; this.expiresAt = expiresAt; this.userAgent = userAgent; this.ipAddress = ipAddress;
    }
    public Long getId() { return id; }
    public User getUser() { return user; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void revoke(RefreshToken replacement) { this.revokedAt = Instant.now(); this.replacedBy = replacement; }
}
