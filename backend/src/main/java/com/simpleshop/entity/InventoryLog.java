package com.simpleshop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inventory_logs")
public class InventoryLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long productId;

    private Long skuId;

    private Integer type;

    private Integer changeQty;

    private Integer beforeStock;

    private Integer afterStock;

    private String bizType;

    private String bizNo;

    private String operator;

    private String remark;

    private LocalDateTime createdAt;
}
