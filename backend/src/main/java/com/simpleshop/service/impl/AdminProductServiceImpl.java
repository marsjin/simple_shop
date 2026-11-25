package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JsonUtil;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Product;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.service.AdminProductService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminProductServiceImpl implements AdminProductService {

    private final ProductMapper productMapper;

    private final CategoryMapper categoryMapper;

    private final OrderItemMapper orderItemMapper;

    private final ObjectMapper objectMapper;

    public AdminProductServiceImpl(ProductMapper productMapper, CategoryMapper categoryMapper,
                                   OrderItemMapper orderItemMapper, ObjectMapper objectMapper) {
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
        this.orderItemMapper = orderItemMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(String keyword, Integer status, Long categoryId, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 10 : size;
        String kw = keyword == null ? "" : keyword.trim();

        Page<Product> result = productMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<Product>()
                        .like(StringUtils.hasText(kw), Product::getName, kw)
                        .eq(status != null, Product::getStatus, status)
                        .eq(categoryId != null && categoryId > 0, Product::getCategoryId, categoryId)
                        .orderByDesc(Product::getCreatedAt));

        List<Map<String, Object>> list = result.getRecords().stream().map(this::toAdminMap).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public Map<String, Object> create(ProductForm form) {
        validate(form, true);
        Product product = new Product();
        applyForm(product, form);
        if (product.getImages() == null) {
            product.setImages("[]");
        }
        if (product.getSpecOptions() == null) {
            product.setSpecOptions("[]");
        }
        if (product.getCoverImage() == null) {
            product.setCoverImage("");
        }
        if (product.getDescription() == null) {
            product.setDescription("");
        }
        product.setSales(0);
        LocalDateTime now = LocalDateTime.now();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productMapper.insert(product);
        return toAdminMap(productMapper.selectById(product.getId()));
    }

    @Override
    public Map<String, Object> update(Long id, ProductForm form) {
        Product product = productMapper.selectById(id);
        if (product == null) {
            throw new BizException("商品不存在");
        }
        validate(form, false);
        applyForm(product, form);
        product.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(product);
        return toAdminMap(productMapper.selectById(id));
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("商品状态不正确");
        }
        Product product = productMapper.selectById(id);
        if (product == null) {
            throw new BizException("商品不存在");
        }
        product.setStatus(status);
        product.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(product);
    }

    @Override
    public void delete(Long id) {
        Product product = productMapper.selectById(id);
        if (product == null) {
            throw new BizException("商品不存在");
        }
        Long itemCount = orderItemMapper.selectCount(new LambdaQueryWrapper<com.simpleshop.entity.OrderItem>()
                .eq(com.simpleshop.entity.OrderItem::getProductId, id));
        if (itemCount != null && itemCount > 0) {
            throw new BizException("该商品已有订单，不能删除，请改为下架");
        }
        productMapper.deleteById(id);
    }

    private void applyForm(Product product, ProductForm form) {
        if (form.getName() != null) {
            product.setName(form.getName().trim());
        }
        if (form.getCategoryId() != null) {
            product.setCategoryId(form.getCategoryId());
        }
        if (form.getPrice() != null) {
            product.setPrice(form.getPrice().setScale(2, RoundingMode.HALF_UP));
        }
        if (form.getStock() != null) {
            product.setStock(form.getStock());
        }
        if (form.getDescription() != null) {
            product.setDescription(form.getDescription());
        }
        if (form.getSpecType() != null) {
            product.setSpecType(form.getSpecType());
        }
        if (form.getStatus() != null) {
            product.setStatus(form.getStatus());
        }
        if (form.getSoldOutHidden() != null) {
            product.setSoldOutHidden(form.getSoldOutHidden());
        }
        if (form.getSort() != null) {
            product.setSort(form.getSort());
        }
        if (form.getImages() != null) {
            product.setImages(JsonUtil.toJson(form.getImages()));
        }
        if (form.getSpecOptions() != null) {
            product.setSpecOptions(JsonUtil.toJson(form.getSpecOptions()));
        }
        if (StringUtils.hasText(form.getCoverImage())) {
            product.setCoverImage(form.getCoverImage().trim());
        } else if (form.getImages() != null && !form.getImages().isEmpty()) {
            product.setCoverImage(form.getImages().get(0));
        }
    }

    private void validate(ProductForm form, boolean creating) {
        if (form == null) {
            throw new BizException("请填写商品信息");
        }
        if (creating && form.getCategoryId() == null) {
            throw new BizException("请选择商品分类");
        }
        if (creating && !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写商品名称");
        }
        if (!creating && form.getName() != null && !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写商品名称");
        }
        if (form.getCategoryId() != null && categoryMapper.selectById(form.getCategoryId()) == null) {
            throw new BizException("商品分类不存在");
        }
        if (creating && form.getPrice() == null) {
            throw new BizException("请填写商品价格");
        }
        if (form.getPrice() != null && form.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException("商品价格不能为负数");
        }
        if (form.getStock() != null && form.getStock() < 0) {
            throw new BizException("商品库存不能为负数");
        }
        if (form.getStatus() != null && form.getStatus() != 0 && form.getStatus() != 1) {
            throw new BizException("商品状态不正确");
        }
        if (form.getSpecType() != null && (form.getSpecType() < 0 || form.getSpecType() > 2)) {
            throw new BizException("规格类型不正确");
        }
    }

    private Map<String, Object> toAdminMap(Product product) {
        Map<String, Object> map = objectMapper.convertValue(product,
                new TypeReference<LinkedHashMap<String, Object>>() {
                });
        map.put("images", JsonUtil.toStringList(product.getImages()));
        map.put("specOptions", JsonUtil.toStringList(product.getSpecOptions()));
        return map;
    }
}
