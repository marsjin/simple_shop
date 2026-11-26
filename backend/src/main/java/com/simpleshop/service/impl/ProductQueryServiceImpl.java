package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JsonUtil;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Category;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.service.ProductQueryService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductQueryServiceImpl implements ProductQueryService {

    private final ProductMapper productMapper;

    private final CategoryMapper categoryMapper;

    private final ProductSkuMapper productSkuMapper;

    private final InventoryMapper inventoryMapper;

    public ProductQueryServiceImpl(ProductMapper productMapper, CategoryMapper categoryMapper,
                                   ProductSkuMapper productSkuMapper, InventoryMapper inventoryMapper) {
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
        this.productSkuMapper = productSkuMapper;
        this.inventoryMapper = inventoryMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(Long categoryId, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;

        List<Long> categoryIds = resolveCategoryIds(categoryId);
        if (categoryId != null && categoryId > 0 && categoryIds.isEmpty()) {
            return new PageResult<>(List.of(), 0, current, pageSize);
        }

        LambdaQueryWrapper<Product> query = new LambdaQueryWrapper<Product>()
                .eq(Product::getStatus, 1)
                .in(!categoryIds.isEmpty(), Product::getCategoryId, categoryIds)
                .and(w -> w.eq(Product::getSoldOutHidden, 0).or()
                        .apply("EXISTS (SELECT 1 FROM inventories i WHERE i.product_id = products.id AND i.stock > 0)"))
                .orderByAsc(Product::getSort)
                .orderByDesc(Product::getCreatedAt);

        Page<Product> result = productMapper.selectPage(new Page<>(current, pageSize), query);
        List<Product> records = result.getRecords();
        Map<Long, Integer> stockByProduct = stockByProduct(records.stream().map(Product::getId).toList());
        List<Map<String, Object>> list = records.stream().map(p -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("name", p.getName());
            item.put("coverImage", p.getCoverImage());
            item.put("price", p.getPrice());
            item.put("stock", stockByProduct.getOrDefault(p.getId(), 0));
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
        List<ProductSku> skus = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, product.getId())
                .eq(ProductSku::getStatus, 1)
                .orderByAsc(ProductSku::getSort)
                .orderByAsc(ProductSku::getId));
        Map<Long, Integer> stockMap = stockMap(skus);

        List<Map<String, Object>> skuList = skus.stream().map(sku -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", sku.getId());
            row.put("specText", sku.getSpecText());
            row.put("price", sku.getPrice());
            row.put("stock", stockMap.getOrDefault(sku.getId(), 0));
            row.put("code", sku.getCode());
            return row;
        }).toList();

        BigDecimal displayPrice = skus.stream()
                .map(ProductSku::getPrice)
                .filter(p -> p != null)
                .min(BigDecimal::compareTo)
                .orElse(product.getPrice());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", product.getId());
        data.put("name", product.getName());
        data.put("coverImage", product.getCoverImage());
        data.put("images", JsonUtil.toStringList(product.getImages()));
        data.put("price", displayPrice);
        data.put("stock", stockMap.values().stream().mapToInt(Integer::intValue).sum());
        data.put("sales", product.getSales());
        data.put("description", product.getDescription() == null ? "" : product.getDescription());
        data.put("specType", product.getSpecType());
        data.put("specOptions", JsonUtil.toStringList(product.getSpecOptions()));
        data.put("status", product.getStatus());
        data.put("skus", skuList);
        return data;
    }

    @Override
    public List<Map<String, Object>> listCategories() {
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getStatus, 1)
                .eq(Category::getShowInNav, 1)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        return categories.stream()
                .map(c -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", c.getId());
                    item.put("parentId", c.getParentId());
                    item.put("level", c.getLevel());
                    item.put("name", c.getName());
                    return item;
                })
                .toList();
    }

    private List<Long> resolveCategoryIds(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return List.of();
        }
        Category category = categoryMapper.selectById(categoryId);
        if (category == null) {
            return List.of();
        }
        String path = category.getPath() == null || category.getPath().isEmpty()
                ? "/" + categoryId + "/" : category.getPath();
        List<Category> tree = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .likeRight(Category::getPath, path));
        return tree.stream().map(Category::getId).collect(Collectors.toList());
    }

    private Map<Long, Integer> stockByProduct(List<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                        .in(Inventory::getProductId, productIds))
                .stream()
                .collect(Collectors.toMap(Inventory::getProductId,
                        i -> i.getStock() == null ? 0 : i.getStock(), Integer::sum));
    }

    private Map<Long, Integer> stockMap(List<ProductSku> skus) {
        if (skus.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = skus.stream().map(ProductSku::getId).toList();
        return inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                        .in(Inventory::getSkuId, ids))
                .stream()
                .collect(Collectors.toMap(Inventory::getSkuId,
                        i -> i.getStock() == null ? 0 : i.getStock(), (a, b) -> a));
    }
}
