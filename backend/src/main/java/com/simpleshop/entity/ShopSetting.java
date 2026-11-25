package com.simpleshop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("shop_settings")
public class ShopSetting {

    @TableId(value = "id", type = IdType.INPUT)
    private Integer id;

    private String shopName;

    private Integer freightType;

    private BigDecimal freightFixed;

    private BigDecimal freightFreeThreshold;

    private String wechatQr;

    private String alipayQr;

    private String payAccountText;

    private String serviceContact;

    private Integer payTimeoutMinutes;

    private Integer autoCompleteDays;

    private LocalDateTime updatedAt;
}
