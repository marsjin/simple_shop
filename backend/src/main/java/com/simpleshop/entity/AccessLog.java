package com.simpleshop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("access_logs")
public class AccessLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** FRONTEND / ADMIN */
    private String source;

    /** PAGE 页面访问 / API 接口访问 */
    private String logType;

    private String pagePath;

    private String pageTitle;

    /** 接口请求方法，如 GET / POST */
    private String requestMethod;

    /** 接口入参（查询参数 + 请求体） */
    private String requestParams;

    /** 接口出参（响应体） */
    private String responseBody;

    private Integer httpStatus;

    private Integer durationMs;

    private Long userId;

    private Long adminId;

    private String ip;

    private String userAgent;

    private String referer;

    private LocalDateTime createdAt;
}
