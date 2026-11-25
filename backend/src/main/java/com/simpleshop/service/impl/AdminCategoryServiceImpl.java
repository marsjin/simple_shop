package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.Category;
import com.simpleshop.entity.Product;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.service.AdminCategoryService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AdminCategoryServiceImpl implements AdminCategoryService {

    private final CategoryMapper categoryMapper;

    private final ProductMapper productMapper;

    public AdminCategoryServiceImpl(CategoryMapper categoryMapper, ProductMapper productMapper) {
        this.categoryMapper = categoryMapper;
        this.productMapper = productMapper;
    }

    @Override
    public List<Category> list() {
        return categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
    }

    @Override
    public Category create(Category form) {
        if (form == null || !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写分类名称");
        }
        Category category = new Category();
        category.setName(form.getName().trim());
        category.setSort(form.getSort() == null ? 0 : form.getSort());
        category.setStatus(checkStatus(form.getStatus()));
        LocalDateTime now = LocalDateTime.now();
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);
        return categoryMapper.selectById(category.getId());
    }

    @Override
    public Category update(Long id, Category form) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException("分类不存在");
        }
        if (form == null) {
            throw new BizException("请填写分类信息");
        }
        if (form.getName() != null) {
            if (!StringUtils.hasText(form.getName())) {
                throw new BizException("请填写分类名称");
            }
            category.setName(form.getName().trim());
        }
        if (form.getSort() != null) {
            category.setSort(form.getSort());
        }
        if (form.getStatus() != null) {
            category.setStatus(checkStatus(form.getStatus()));
        }
        category.setUpdatedAt(LocalDateTime.now());
        categoryMapper.updateById(category);
        return categoryMapper.selectById(id);
    }

    @Override
    public void delete(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException("分类不存在");
        }
        Long productCount = productMapper.selectCount(new LambdaQueryWrapper<Product>()
                .eq(Product::getCategoryId, id));
        if (productCount != null && productCount > 0) {
            throw new BizException("该分类下还有商品，不能删除");
        }
        categoryMapper.deleteById(id);
    }

    private int checkStatus(Integer status) {
        if (status == null) {
            return 1;
        }
        if (status != 0 && status != 1) {
            throw new BizException("分类状态不正确");
        }
        return status;
    }
}
