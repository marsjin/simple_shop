package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JsonUtil;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Category;
import com.simpleshop.entity.Product;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.service.ProductQueryService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProductQueryServiceImpl implements ProductQueryService {

    private final ProductMapper productMapper;

    private final CategoryMapper categoryMapper;

    public ProductQueryServiceImpl(ProductMapper productMapper, CategoryMapper categoryMapper) {
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(Long categoryId, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;

        LambdaQueryWrapper<Product> query = new LambdaQueryWrapper<Product>()
                .eq(Product::getStatus, 1)
                .eq(categoryId != null && categoryId > 0, Product::getCategoryId, categoryId)
                .and(w -> w.eq(Product::getSoldOutHidden, 0).or().gt(Product::getStock, 0))
                .orderByAsc(Product::getSort)
                .orderByDesc(Product::getCreatedAt);

        Page<Product> result = productMapper.selectPage(new Page<>(current, pageSize), query);
        List<Map<String, Object>> list = result.getRecords().stream().map(p -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("name", p.getName());
            item.put("coverImage", p.getCoverImage());
            item.put("price", p.getPrice());
            item.put("stock", p.getStock());
            item.put("sales", p.getSales());
            return item;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public Map<String, Object> detail(Long id) {
        Product product = id == null ? null : productMapper.selectById(id);
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            throw new BizException("商品已下架");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", product.getId());
        data.put("name", product.getName());
        data.put("coverImage", product.getCoverImage());
        data.put("images", JsonUtil.toStringList(product.getImages()));
        data.put("price", product.getPrice());
        data.put("stock", product.getStock());
        data.put("sales", product.getSales());
        data.put("description", product.getDescription() == null ? "" : product.getDescription());
        data.put("specType", product.getSpecType());
        data.put("specOptions", JsonUtil.toStringList(product.getSpecOptions()));
        data.put("status", product.getStatus());
        return data;
    }

    @Override
    public List<Map<String, Object>> listCategories() {
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getStatus, 1)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        return categories.stream()
                .map(c -> Map.<String, Object>of("id", c.getId(), "name", c.getName()))
                .toList();
    }
}
