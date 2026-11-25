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

    private String pagePath;

    private String pageTitle;

    private Long userId;

    private Long adminId;

    private String ip;

    private String userAgent;

    private String referer;

    private LocalDateTime createdAt;
}
