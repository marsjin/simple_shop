package com.simpleshop.service;

import com.simpleshop.common.PageResult;

import java.util.Map;

public interface InventoryService {

    void init(Long productId, Long skuId, int stock, String operator, String remark);

    void deduct(Long skuId, int quantity, String orderNo);

    boolean restore(Long skuId, int quantity, String orderNo, String remark);

    void adjust(Long skuId, int changeQty, int type, String remark, String operator);

    void syncProductStock(Long productId);

    PageResult<Map<String, Object>> ledger(String keyword, Boolean lowStock, long page, long size);

    PageResult<Map<String, Object>> logs(Long skuId, Integer type, String startTime, String endTime,
                                         long page, long size);
}
