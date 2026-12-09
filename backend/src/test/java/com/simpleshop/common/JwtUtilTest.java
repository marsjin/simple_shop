package com.simpleshop.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilTest {

    private static final String SECRET = "unit-test-secret-key-with-enough-length-0123456789";

    private final JwtUtil jwtUtil = new JwtUtil(SECRET, 120, 30, 120, 7);

    @Test
    void accessTokenCarriesTypeRoleAndVersion() {
        Claims claims = jwtUtil.parse(jwtUtil.createUserToken(7L, 3));

        assertEquals("7", claims.getSubject());
        assertEquals("USER", claims.get("role", String.class));
        assertEquals(JwtUtil.TYPE_ACCESS, claims.get("type", String.class));
        assertFalse(jwtUtil.isRefresh(claims));
        assertEquals(3, jwtUtil.version(claims));
    }

    @Test
    void refreshTokenIsMarkedAsRefresh() {
        Claims claims = jwtUtil.parse(jwtUtil.createAdminRefreshToken(9L, 5));

        assertEquals("9", claims.getSubject());
        assertEquals("ADMIN", claims.get("role", String.class));
        assertTrue(jwtUtil.isRefresh(claims));
        assertEquals(5, jwtUtil.version(claims));
    }

    @Test
    void oldTokenWithoutTypeAndVersionIsTreatedAsAccessVersionZero() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String oldToken = Jwts.builder()
                .subject("1")
                .claim("role", "USER")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(key)
                .compact();

        Claims claims = jwtUtil.parse(oldToken);

        assertFalse(jwtUtil.isRefresh(claims));
        assertEquals(0, jwtUtil.version(claims));
    }

    @Test
    void normalizeVersionTreatsNullAsZero() {
        assertEquals(0, JwtUtil.normalizeVersion(null));
        assertEquals(4, JwtUtil.normalizeVersion(4));
    }
}
