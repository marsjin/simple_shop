package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.CartItem;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.mapper.CartItemMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.service.CartService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CartServiceImpl implements CartService {

    private static final int MAX_QUANTITY = 99;

    private final CartItemMapper cartItemMapper;

    private final ProductSkuMapper productSkuMapper;

    private final ProductMapper productMapper;

    private final InventoryMapper inventoryMapper;

    public CartServiceImpl(CartItemMapper cartItemMapper, ProductSkuMapper productSkuMapper,
                           ProductMapper productMapper, InventoryMapper inventoryMapper) {
        this.cartItemMapper = cartItemMapper;
        this.productSkuMapper = productSkuMapper;
        this.productMapper = productMapper;
        this.inventoryMapper = inventoryMapper;
    }

    @Override
    public Map<String, Object> list(Long userId) {
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .orderByDesc(CartItem::getUpdatedAt)
                .orderByDesc(CartItem::getId));
        Map<Long, ProductSku> skuMap = loadSkus(items);
        Map<Long, Product> productMap = loadProducts(items);
        Map<Long, Integer> stockMap = loadStocks(items);

        List<Map<String, Object>> rows = items.stream().map(item -> {
            ProductSku sku = skuMap.get(item.getSkuId());
            Product product = productMap.get(item.getProductId());
            int stock = stockMap.getOrDefault(item.getSkuId(), 0);
            BigDecimal price = sku == null || sku.getPrice() == null ? BigDecimal.ZERO : sku.getPrice();
            boolean available = product != null && product.getStatus() != null && product.getStatus() == 1
                    && sku != null && sku.getStatus() != null && sku.getStatus() == 1
                    && stock > 0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", item.getId());
            row.put("productId", item.getProductId());
            row.put("skuId", item.getSkuId());
            row.put("productName", product == null ? "" : product.getName());
            row.put("coverImage", product == null ? "" : product.getCoverImage());
            row.put("specText", sku == null ? "" : sku.getSpecText());
            row.put("price", price);
            row.put("stock", stock);
            row.put("quantity", item.getQuantity());
            row.put("checked", item.getChecked());
            row.put("subtotal", price.multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP));
            row.put("available", available);
            row.put("productStatus", product == null ? 0 : product.getStatus());
            return row;
        }).toList();

        int count = items.stream().mapToInt(i -> i.getQuantity() == null ? 0 : i.getQuantity()).sum();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", rows);
        data.put("count", count);
        return data;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> add(Long userId, Long skuId, int quantity) {
        if (skuId == null || skuId <= 0) {
            throw new BizException("请选择商品规格");
        }
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new BizException("购买数量需在 1-99 之间");
        }
        ProductSku sku = productSkuMapper.selectById(skuId);
        if (sku == null || sku.getStatus() == null || sku.getStatus() != 1) {
            throw new BizException("商品规格已失效");
        }
        Product product = productMapper.selectById(sku.getProductId());
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            throw new BizException("商品已下架");
        }
        Inventory inventory = inventoryMapper.selectBySkuId(skuId);
        int stock = inventory == null || inventory.getStock() == null ? 0 : inventory.getStock();
        if (stock <= 0) {
            throw new BizException("商品「" + product.getName() + specText(sku) + "」已售罄");
        }

        CartItem exists = cartItemMapper.selectOne(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getSkuId, skuId));
        int target = quantity;
        if (exists != null) {
            target = (exists.getQuantity() == null ? 0 : exists.getQuantity()) + quantity;
        }
        if (target > MAX_QUANTITY) {
            throw new BizException("单个规格最多购买 99 件");
        }
        if (target > stock) {
            throw new BizException("商品「" + product.getName() + specText(sku) + "」库存不足，仅剩 "
                    + stock + " 件");
        }

        LocalDateTime now = LocalDateTime.now();
        if (exists == null) {
            CartItem item = new CartItem();
            item.setUserId(userId);
            item.setProductId(sku.getProductId());
            item.setSkuId(skuId);
            item.setQuantity(quantity);
            item.setChecked(1);
            item.setCreatedAt(now);
            item.setUpdatedAt(now);
            cartItemMapper.insert(item);
        } else {
            exists.setQuantity(target);
            exists.setChecked(1);
            exists.setUpdatedAt(now);
            cartItemMapper.updateById(exists);
        }
        return list(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long userId, Long id, Integer quantity, Boolean checked) {
        CartItem item = getOwned(userId, id);
        if (quantity != null) {
            if (quantity < 1 || quantity > MAX_QUANTITY) {
                throw new BizException("购买数量需在 1-99 之间");
            }
            Inventory inventory = inventoryMapper.selectBySkuId(item.getSkuId());
            int stock = inventory == null || inventory.getStock() == null ? 0 : inventory.getStock();
            if (quantity > stock) {
                throw new BizException("库存不足，仅剩 " + stock + " 件");
            }
            item.setQuantity(quantity);
        }
        if (checked != null) {
            item.setChecked(checked ? 1 : 0);
        }
        item.setUpdatedAt(LocalDateTime.now());
        cartItemMapper.updateById(item);
    }

    @Override
    public void remove(Long userId, Long id) {
        CartItem item = getOwned(userId, id);
        cartItemMapper.deleteById(item.getId());
    }

    @Override
    public void clear(Long userId) {
        cartItemMapper.delete(new LambdaQueryWrapper<CartItem>().eq(CartItem::getUserId, userId));
    }

    private CartItem getOwned(Long userId, Long id) {
        CartItem item = id == null ? null : cartItemMapper.selectById(id);
        if (item == null || !item.getUserId().equals(userId)) {
            throw new BizException("购物车商品不存在");
        }
        return item;
    }

    private Map<Long, ProductSku> loadSkus(List<CartItem> items) {
        List<Long> ids = items.stream().map(CartItem::getSkuId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return productSkuMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ProductSku::getId, s -> s));
    }

    private Map<Long, Product> loadProducts(List<CartItem> items) {
        List<Long> ids = items.stream().map(CartItem::getProductId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return productMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
    }

    private Map<Long, Integer> loadStocks(List<CartItem> items) {
        List<Long> ids = items.stream().map(CartItem::getSkuId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                        .in(Inventory::getSkuId, ids))
                .stream()
                .collect(Collectors.toMap(Inventory::getSkuId,
                        i -> i.getStock() == null ? 0 : i.getStock(), (a, b) -> a));
    }

    private String specText(ProductSku sku) {
        return StringUtils.hasText(sku.getSpecText()) ? "（" + sku.getSpecText() + "）" : "";
    }
}
