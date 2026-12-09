package com.simpleshop.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.AccessLog;
import com.simpleshop.mapper.AccessLogMapper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class AccessLogService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final AccessLogMapper accessLogMapper;

    public AccessLogService(AccessLogMapper accessLogMapper) {
        this.accessLogMapper = accessLogMapper;
    }

    @Async("accessLogExecutor")
    public void record(String source, String pagePath, String pageTitle, Long userId, Long adminId,
                       String ip, String userAgent, String referer) {
        AccessLog log = new AccessLog();
        log.setSource("ADMIN".equals(source) ? "ADMIN" : "FRONTEND");
        log.setLogType("PAGE");
        log.setPagePath(cut(pagePath, 200));
        log.setPageTitle(cut(pageTitle, 100));
        log.setUserId(userId);
        log.setAdminId(adminId);
        log.setIp(cut(ip, 64));
        log.setUserAgent(cut(userAgent, 500));
        log.setReferer(cut(referer, 500));
        log.setCreatedAt(LocalDateTime.now());
        accessLogMapper.insert(log);
    }

    @Async("accessLogExecutor")
    public void recordApi(String source, String method, String path, String params, String responseBody,
                          Integer httpStatus, Long durationMs, Long userId, Long adminId,
                          String ip, String userAgent) {
        AccessLog log = new AccessLog();
        log.setSource("ADMIN".equals(source) ? "ADMIN" : "FRONTEND");
        log.setLogType("API");
        log.setPagePath(cut(path, 200));
        log.setPageTitle(cut(method + " " + path, 100));
        log.setRequestMethod(cut(method, 10));
        log.setRequestParams(cut(params, 4000));
        log.setResponseBody(cut(responseBody, 8000));
        log.setHttpStatus(httpStatus);
        log.setDurationMs(durationMs == null ? null : durationMs.intValue());
        log.setUserId(userId);
        log.setAdminId(adminId);
        log.setIp(cut(ip, 64));
        log.setUserAgent(cut(userAgent, 500));
        log.setReferer("");
        log.setCreatedAt(LocalDateTime.now());
        accessLogMapper.insert(log);
    }

    public PageResult<AccessLog> page(long current, long size, String source, String logType, String keyword,
                                      String startDate, String endDate) {
        long pageNum = current < 1 ? 1 : current;
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        LocalDateTime start = parseStart(startDate);
        LocalDateTime end = parseEnd(endDate);
        LambdaQueryWrapper<AccessLog> query = new LambdaQueryWrapper<AccessLog>()
                .eq(StringUtils.hasText(source), AccessLog::getSource, source)
                .eq(StringUtils.hasText(logType), AccessLog::getLogType, logType)
                .ge(start != null, AccessLog::getCreatedAt, start)
                .le(end != null, AccessLog::getCreatedAt, end)
                .orderByDesc(AccessLog::getId);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            query.and(w -> w.like(AccessLog::getPagePath, kw)
                    .or().like(AccessLog::getPageTitle, kw)
                    .or().like(AccessLog::getIp, kw));
        }
        Page<AccessLog> result = accessLogMapper.selectPage(new Page<>(pageNum, pageSize), query);
        return new PageResult<>(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }

    private LocalDateTime parseStart(String date) {
        try {
            return LocalDate.parse(date, DAY).atStartOfDay();
        } catch (Exception e) {
            return null;
        }
    }

    private LocalDateTime parseEnd(String date) {
        try {
            return LocalDate.parse(date, DAY).atTime(23, 59, 59);
        } catch (Exception e) {
            return null;
        }
    }

    private String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() > max ? text.substring(0, max) : text;
    }
}
