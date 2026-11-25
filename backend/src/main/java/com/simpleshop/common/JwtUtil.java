package com.simpleshop.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey key;

    private final long userTtlSeconds;

    private final long adminTtlSeconds;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.user-ttl-days:30}") long userTtlDays,
                   @Value("${jwt.admin-ttl-hours:2}") long adminTtlHours) {
        if (secret == null || secret.trim().length() < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET 未配置或长度不足 32 位，请在 application-local.yml 或环境变量中配置");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.userTtlSeconds = userTtlDays * 24 * 3600;
        this.adminTtlSeconds = adminTtlHours * 3600;
    }

    public String createUserToken(Long userId) {
        return build(userId, "USER", userTtlSeconds);
    }

    public String createAdminToken(Long adminId) {
        return build(adminId, "ADMIN", adminTtlSeconds);
    }

    private String build(Long id, String role, long ttlSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(id))
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
