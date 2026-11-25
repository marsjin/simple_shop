package com.simpleshop.service;

import com.simpleshop.entity.Category;

import java.util.List;

public interface AdminCategoryService {

    List<Category> list();

    Category create(Category form);

    Category update(Long id, Category form);

    void delete(Long id);
}
