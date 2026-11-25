package com.simpleshop.service;

import java.util.Map;

public interface CartService {

    Map<String, Object> list(Long userId);

    Map<String, Object> add(Long userId, Long skuId, int quantity);

    void update(Long userId, Long id, Integer quantity, Boolean checked);

    void remove(Long userId, Long id);

    void clear(Long userId);
}
