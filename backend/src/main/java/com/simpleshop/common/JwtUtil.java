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

    /** 访问令牌：用于常规接口鉴权，有效期短 */
    public static final String TYPE_ACCESS = "ACCESS";

    /** 刷新令牌：仅用于换取新的访问令牌，有效期长 */
    public static final String TYPE_REFRESH = "REFRESH";

    private final SecretKey key;

    private final long userAccessSeconds;

    private final long userRefreshSeconds;

    private final long adminAccessSeconds;

    private final long adminRefreshSeconds;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.user-access-minutes:120}") long userAccessMinutes,
                   @Value("${jwt.user-refresh-days:30}") long userRefreshDays,
                   @Value("${jwt.admin-access-minutes:120}") long adminAccessMinutes,
                   @Value("${jwt.admin-refresh-days:7}") long adminRefreshDays) {
        if (secret == null || secret.trim().length() < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET 未配置或长度不足 32 位，请在 application-local.yml 或环境变量中配置");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.userAccessSeconds = userAccessMinutes * 60;
        this.userRefreshSeconds = userRefreshDays * 24 * 3600;
        this.adminAccessSeconds = adminAccessMinutes * 60;
        this.adminRefreshSeconds = adminRefreshDays * 24 * 3600;
    }

    public String createUserToken(Long userId, int version) {
        return build(userId, "USER", version, TYPE_ACCESS, userAccessSeconds);
    }

    public String createUserRefreshToken(Long userId, int version) {
        return build(userId, "USER", version, TYPE_REFRESH, userRefreshSeconds);
    }

    public String createAdminToken(Long adminId, int version) {
        return build(adminId, "ADMIN", version, TYPE_ACCESS, adminAccessSeconds);
    }

    public String createAdminRefreshToken(Long adminId, int version) {
        return build(adminId, "ADMIN", version, TYPE_REFRESH, adminRefreshSeconds);
    }

    private String build(Long id, String role, int version, String type, long ttlSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(id))
                .claim("role", role)
                .claim("type", type)
                .claim("ver", version)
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

    /**
     * 是否为刷新令牌。老版本签发的令牌没有 type 声明，按访问令牌处理以保持平滑兼容。
     */
    public boolean isRefresh(Claims claims) {
        return TYPE_REFRESH.equals(claims.get("type", String.class));
    }

    /**
     * 读取令牌版本。老版本令牌没有 ver 声明，按 0 处理。
     */
    public int version(Claims claims) {
        Object ver = claims.get("ver");
        return ver instanceof Number ? ((Number) ver).intValue() : 0;
    }

    /**
     * 数据库中的版本号可能为 null（历史数据），统一归一为 0。
     */
    public static int normalizeVersion(Integer version) {
        return version == null ? 0 : version;
    }
}
