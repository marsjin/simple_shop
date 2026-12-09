package com.simpleshop.service.impl;

import com.simpleshop.common.BizException;
import com.simpleshop.common.JwtUtil;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.User;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.UserMapper;
import com.simpleshop.service.PermissionService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplRefreshTest {

    private static final String SECRET = "unit-test-secret-key-with-enough-length-0123456789";

    @Mock
    private UserMapper userMapper;

    @Mock
    private AdminMapper adminMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PermissionService permissionService;

    private final JwtUtil jwtUtil = new JwtUtil(SECRET, 120, 30, 120, 7);

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(userMapper, adminMapper, jwtUtil, passwordEncoder, permissionService);
    }

    @Test
    void refreshUserIssuesNewAccessTokenWhenVersionMatches() {
        User user = user(1L, 2, 1, 0);
        when(userMapper.selectById(1L)).thenReturn(user);

        Map<String, Object> data = authService.refreshUser(jwtUtil.createUserRefreshToken(1L, 2));

        Claims claims = jwtUtil.parse((String) data.get("token"));
        assertEquals("1", claims.getSubject());
        assertEquals(JwtUtil.TYPE_ACCESS, claims.get("type", String.class));
        assertFalse(jwtUtil.isRefresh(claims));
        assertEquals(2, jwtUtil.version(claims));
    }

    @Test
    void refreshUserRejectsVersionMismatch() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, 3, 1, 0));

        BizException error = assertThrows(BizException.class,
                () -> authService.refreshUser(jwtUtil.createUserRefreshToken(1L, 2)));

        assertEquals(401, error.getCode());
    }

    @Test
    void refreshUserRejectsAccessTokenUsedAsRefreshToken() {
        BizException error = assertThrows(BizException.class,
                () -> authService.refreshUser(jwtUtil.createUserToken(1L, 0)));

        assertEquals(401, error.getCode());
    }

    @Test
    void refreshUserRejectsDisabledUser() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, 2, 0, 0));

        BizException error = assertThrows(BizException.class,
                () -> authService.refreshUser(jwtUtil.createUserRefreshToken(1L, 2)));

        assertEquals(401, error.getCode());
    }

    @Test
    void refreshAdminIssuesNewAccessTokenWhenVersionMatches() {
        Admin admin = admin(5L, 4, 1);
        when(adminMapper.selectById(5L)).thenReturn(admin);

        Map<String, Object> data = authService.refreshAdmin(jwtUtil.createAdminRefreshToken(5L, 4));

        Claims claims = jwtUtil.parse((String) data.get("token"));
        assertEquals("5", claims.getSubject());
        assertEquals(JwtUtil.TYPE_ACCESS, claims.get("type", String.class));
        assertEquals(4, jwtUtil.version(claims));
    }

    @Test
    void refreshAdminRejectsVersionMismatch() {
        when(adminMapper.selectById(5L)).thenReturn(admin(5L, 4, 1));

        BizException error = assertThrows(BizException.class,
                () -> authService.refreshAdmin(jwtUtil.createAdminRefreshToken(5L, 3)));

        assertEquals(401, error.getCode());
    }

    private User user(Long id, int version, int status, int deleted) {
        User user = new User();
        user.setId(id);
        user.setTokenVersion(version);
        user.setStatus(status);
        user.setDeleted(deleted);
        return user;
    }

    private Admin admin(Long id, int version, int status) {
        Admin admin = new Admin();
        admin.setId(id);
        admin.setTokenVersion(version);
        admin.setStatus(status);
        return admin;
    }
}
