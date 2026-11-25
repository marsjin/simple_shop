package com.simpleshop.service;

import com.simpleshop.common.PageResult;

import java.util.List;
import java.util.Map;

public interface ProductQueryService {

    PageResult<Map<String, Object>> list(Long categoryId, long page, long size);

    Map<String, Object> detail(Long id);

    List<Map<String, Object>> listCategories();
}
