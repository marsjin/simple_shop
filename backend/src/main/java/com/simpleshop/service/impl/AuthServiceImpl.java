package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JwtUtil;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.User;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.UserMapper;
import com.simpleshop.service.AuthService;
import com.simpleshop.service.PermissionService;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final String DEV_CODE = "123456";

    private final UserMapper userMapper;

    private final AdminMapper adminMapper;

    private final JwtUtil jwtUtil;

    private final PasswordEncoder passwordEncoder;

    private final PermissionService permissionService;

    public AuthServiceImpl(UserMapper userMapper, AdminMapper adminMapper,
                           JwtUtil jwtUtil, PasswordEncoder passwordEncoder,
                           PermissionService permissionService) {
        this.userMapper = userMapper;
        this.adminMapper = adminMapper;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.permissionService = permissionService;
    }

    @Override
    public String sendCode(String phone) {
        checkPhone(phone);
        log.info("发送验证码 phone={}", maskPhone(phone));
        return DEV_CODE;
    }

    @Override
    public Map<String, Object> login(String phone, String code) {
        checkPhone(phone);
        if (!StringUtils.hasText(code)) {
            throw new BizException("请输入验证码");
        }
        if (!DEV_CODE.equals(code)) {
            log.warn("用户登录失败 phone={} reason=验证码错误", maskPhone(phone));
            throw new BizException("验证码错误");
        }
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
        LocalDateTime now = LocalDateTime.now();
        if (user == null) {
            user = new User();
            user.setPhone(phone);
            user.setNickname("用户" + phone.substring(phone.length() - 4));
            user.setStatus(1);
            user.setLastLoginAt(now);
            user.setCreatedAt(now);
            user.setUpdatedAt(now);
            userMapper.insert(user);
        } else {
            if (user.getStatus() != null && user.getStatus() == 0) {
                log.warn("用户登录失败 phone={} reason=账号已禁用", maskPhone(phone));
                throw new BizException(403, "该账号已被禁用");
            }
            user.setLastLoginAt(now);
            user.setUpdatedAt(now);
            userMapper.updateById(user);
        }
        log.info("用户登录成功 userId={} phone={}", user.getId(), maskPhone(phone));
        int version = JwtUtil.normalizeVersion(user.getTokenVersion());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createUserToken(user.getId(), version));
        data.put("refreshToken", jwtUtil.createUserRefreshToken(user.getId(), version));
        data.put("user", userInfo(user));
        return data;
    }

    @Override
    public Map<String, Object> adminLogin(String username, String password) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new BizException("请输入用户名和密码");
        }
        Admin admin = adminMapper.selectOne(new LambdaQueryWrapper<Admin>().eq(Admin::getUsername, username));
        if (admin == null || !passwordEncoder.matches(password, admin.getPassword())) {
            log.warn("管理员登录失败 username={} reason=用户名或密码错误", username);
            throw new BizException("用户名或密码错误");
        }
        if (admin.getStatus() != null && admin.getStatus() == 0) {
            log.warn("管理员登录失败 username={} reason=账号已禁用", username);
            throw new BizException(403, "该账号已被禁用");
        }
        LocalDateTime now = LocalDateTime.now();
        admin.setLastLoginAt(now);
        adminMapper.updateById(admin);

        Map<String, Object> adminInfo = new LinkedHashMap<>();
        adminInfo.put("id", admin.getId());
        adminInfo.put("username", admin.getUsername());
        adminInfo.put("name", admin.getName());
        adminInfo.put("status", admin.getStatus());

        log.info("管理员登录成功 adminId={} username={}", admin.getId(), admin.getUsername());
        int version = JwtUtil.normalizeVersion(admin.getTokenVersion());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createAdminToken(admin.getId(), version));
        data.put("refreshToken", jwtUtil.createAdminRefreshToken(admin.getId(), version));
        data.put("admin", adminInfo);
        data.put("permissions", permissionService.permissions(admin.getId()));
        data.put("menus", permissionService.menuTree(admin.getId()));
        data.put("superAdmin", permissionService.isSuperAdmin(admin.getId()));
        return data;
    }

    @Override
    public Map<String, Object> refreshUser(String refreshToken) {
        Claims claims = parseRefreshToken(refreshToken, "USER");
        Long userId = Long.valueOf(claims.getSubject());
        int version = jwtUtil.version(claims);
        User user = userMapper.selectById(userId);
        if (user == null
                || (user.getStatus() != null && user.getStatus() == 0)
                || (user.getDeleted() != null && user.getDeleted() == 1)) {
            throw new BizException(401, "账号不可用，请重新登录");
        }
        if (JwtUtil.normalizeVersion(user.getTokenVersion()) != version) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createUserToken(userId, version));
        return data;
    }

    @Override
    public Map<String, Object> refreshAdmin(String refreshToken) {
        Claims claims = parseRefreshToken(refreshToken, "ADMIN");
        Long adminId = Long.valueOf(claims.getSubject());
        int version = jwtUtil.version(claims);
        Admin admin = adminMapper.selectById(adminId);
        if (admin == null || (admin.getStatus() != null && admin.getStatus() == 0)) {
            throw new BizException(401, "账号已被禁用");
        }
        if (JwtUtil.normalizeVersion(admin.getTokenVersion()) != version) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtil.createAdminToken(adminId, version));
        return data;
    }

    /**
     * 解析并校验刷新令牌：必须有效、type=REFRESH、角色匹配。
     */
    private Claims parseRefreshToken(String refreshToken, String expectedRole) {
        if (!StringUtils.hasText(refreshToken)) {
            throw new BizException(401, "缺少刷新令牌");
        }
        Claims claims;
        try {
            claims = jwtUtil.parse(refreshToken.trim());
        } catch (Exception e) {
            throw new BizException(401, "刷新令牌已过期，请重新登录");
        }
        if (!jwtUtil.isRefresh(claims)) {
            throw new BizException(401, "刷新令牌无效");
        }
        if (!expectedRole.equals(claims.get("role", String.class))) {
            throw new BizException(401, "刷新令牌无效");
        }
        return claims;
    }

    @Override
    public Map<String, Object> profile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(401, "用户不存在，请重新登录");
        }
        return userInfo(user);
    }

    private Map<String, Object> userInfo(User user) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", user.getId());
        info.put("phone", user.getPhone());
        info.put("nickname", user.getNickname());
        return info;
    }

    private void checkPhone(String phone) {
        if (!StringUtils.hasText(phone) || !phone.trim().matches("^1\\d{10}$")) {
            throw new BizException("请输入正确的手机号");
        }
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() != 11) {
            return "-";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
