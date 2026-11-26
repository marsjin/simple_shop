package com.simpleshop.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;

/**
 * 客户端 IP 解析工具：优先取 IPv4 地址，并将 IPv6 回环地址归一化为 127.0.0.1。
 */
public final class IpUtils {

    private IpUtils() {
    }

    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            String[] parts = forwarded.split(",");
            String first = null;
            for (String part : parts) {
                String candidate = normalize(part.trim());
                if (!StringUtils.hasText(candidate)) {
                    continue;
                }
                if (first == null) {
                    first = candidate;
                }
                if (isIpv4(candidate)) {
                    return candidate;
                }
            }
            if (first != null) {
                return first;
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return normalize(realIp.trim());
        }
        return normalize(request.getRemoteAddr());
    }

    /**
     * 归一化 IP：去端口/方括号/网卡标识，IPv6 回环转 IPv4 回环，IPv4 映射地址还原为 IPv4。
     */
    public static String normalize(String ip) {
        if (!StringUtils.hasText(ip)) {
            return "";
        }
        String value = ip.trim();
        if (value.startsWith("[") && value.contains("]")) {
            value = value.substring(1, value.indexOf(']'));
        }
        int zone = value.indexOf('%');
        if (zone > 0) {
            value = value.substring(0, zone);
        }
        if ("::1".equals(value) || "0:0:0:0:0:0:0:1".equalsIgnoreCase(value)) {
            return "127.0.0.1";
        }
        if (value.startsWith("::ffff:")) {
            String mapped = value.substring(7);
            if (isIpv4(mapped)) {
                return mapped;
            }
        }
        return value;
    }

    public static boolean isIpv4(String ip) {
        if (!StringUtils.hasText(ip)) {
            return false;
        }
        String[] parts = ip.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            for (char c : part.toCharArray()) {
                if (!Character.isDigit(c)) {
                    return false;
                }
            }
            if (Integer.parseInt(part) > 255) {
                return false;
            }
        }
        return true;
    }
}
