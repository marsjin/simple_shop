package com.simpleshop.service;

import lombok.Data;

import java.util.Map;

public interface AuthService {

    String sendCode(String phone);

    Map<String, Object> login(String phone, String code);

    Map<String, Object> adminLogin(String username, String password);

    Map<String, Object> profile(Long userId);

    @Data
    class CodeRequest {
        private String phone;
    }

    @Data
    class LoginRequest {
        private String phone;
        private String code;
    }

    @Data
    class AdminLoginRequest {
        private String username;
        private String password;
    }
}
