package com.simpleshop.service;

import com.simpleshop.entity.Category;

import java.util.List;
import java.util.Map;

public interface AdminCategoryService {

    List<Map<String, Object>> tree();

    Category create(Category form);

    Category update(Long id, Category form);

    void delete(Long id);
}
