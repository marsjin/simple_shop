package com.simpleshop.service;

import com.simpleshop.common.PageResult;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface AdminProductService {

    PageResult<Map<String, Object>> list(String keyword, Integer status, Long categoryId, long page, long size);

    Map<String, Object> create(ProductForm form);

    Map<String, Object> update(Long id, ProductForm form);

    void updateStatus(Long id, Integer status);

    void delete(Long id);

    @Data
    class ProductForm {
        private Long categoryId;
        private String name;
        private String coverImage;
        private List<String> images;
        private BigDecimal price;
        private String description;
        private Integer specType;
        private List<String> specOptions;
        private Integer status;
        private Integer soldOutHidden;
        private Integer sort;
        private List<SkuForm> skus;
    }

    @Data
    class SkuForm {
        private Long id;
        private String specText;
        private BigDecimal price;
        private Integer stock;
        private String code;
        private Integer status;
    }
}
