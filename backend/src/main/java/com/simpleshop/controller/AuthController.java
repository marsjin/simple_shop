package com.simpleshop.controller;

import com.simpleshop.common.BizException;
import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.common.ratelimit.RateLimit;
import com.simpleshop.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @RateLimit(name = "sms-ip", permits = 5, windowSeconds = 60)
    @RateLimit(name = "sms-phone", permits = 10, windowSeconds = 60, identity = "#request.phone")
    @PostMapping("/auth/code")
    public Result<Map<String, Object>> sendCode(@RequestBody AuthService.CodeRequest request) {
        String code = authService.sendCode(request == null ? null : request.getPhone());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", code);
        return Result.ok(data);
    }

    @RateLimit(name = "login-ip", permits = 10, windowSeconds = 60)
    @PostMapping("/auth/login")
    public Result<Map<String, Object>> login(@RequestBody AuthService.LoginRequest request) {
        if (request == null) {
            throw new BizException("请填写手机号和验证码");
        }
        return Result.ok(authService.login(request.getPhone(), request.getCode()));
    }

    @GetMapping("/user/profile")
    public Result<Map<String, Object>> profile() {
        return Result.ok(authService.profile(UserContext.userId()));
    }

    @RateLimit(name = "refresh-ip", permits = 30, windowSeconds = 60)
    @PostMapping("/auth/refresh")
    public Result<Map<String, Object>> refresh(@RequestBody AuthService.RefreshRequest request) {
        if (request == null) {
            throw new BizException("缺少刷新令牌");
        }
        return Result.ok(authService.refreshUser(request.getRefreshToken()));
    }
}
