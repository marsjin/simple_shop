package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.InventoryLog;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.mapper.InventoryLogMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.service.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
public class InventoryServiceImpl implements InventoryService {

    private static final String BIZ_ORDER = "ORDER";
    private static final String BIZ_MANUAL = "MANUAL";
    private static final String BIZ_INIT = "INIT";

    private final InventoryMapper inventoryMapper;

    private final InventoryLogMapper inventoryLogMapper;

    private final ProductSkuMapper productSkuMapper;

    private final ProductMapper productMapper;

    public InventoryServiceImpl(InventoryMapper inventoryMapper, InventoryLogMapper inventoryLogMapper,
                                ProductSkuMapper productSkuMapper, ProductMapper productMapper) {
        this.inventoryMapper = inventoryMapper;
        this.inventoryLogMapper = inventoryLogMapper;
        this.productSkuMapper = productSkuMapper;
        this.productMapper = productMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void init(Long productId, Long skuId, int stock, String operator, String remark) {
        if (inventoryMapper.selectBySkuId(skuId) != null) {
            return;
        }
        Inventory inventory = new Inventory();
        inventory.setProductId(productId);
        inventory.setSkuId(skuId);
        inventory.setStock(Math.max(stock, 0));
        inventory.setLockedStock(0);
        inventory.setVersion(0);
        inventory.setCreatedAt(LocalDateTime.now());
        inventory.setUpdatedAt(LocalDateTime.now());
        inventoryMapper.insert(inventory);
        writeLog(productId, skuId, 1, stock, 0, stock, BIZ_INIT, "INIT-" + skuId, operator, remark);
        syncProductStock(productId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deduct(Long skuId, int quantity, String orderNo) {
        if (quantity < 1) {
            throw new BizException("购买数量不正确");
        }
        Inventory inventory = inventoryMapper.lockBySkuId(skuId);
        if (inventory == null) {
            throw new BizException("商品库存记录不存在，请刷新后重试");
        }
        ProductSku sku = productSkuMapper.selectById(skuId);
        Product product = sku == null ? null : productMapper.selectById(sku.getProductId());
        String label = describe(product, sku);
        if (inventory.getStock() == null || inventory.getStock() < quantity) {
            int remain = inventory.getStock() == null ? 0 : inventory.getStock();
            throw new BizException(400, label + "库存不足，仅剩 " + remain + " 件");
        }
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            throw new BizException(label + "已下架");
        }
        int before = inventory.getStock();
        int after = before - quantity;
        inventoryMapper.updateStock(skuId, after);
        writeLog(inventory.getProductId(), skuId, 3, -quantity, before, after,
                BIZ_ORDER, orderNo, "SYSTEM", "下单扣减");
        syncProductStock(inventory.getProductId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean restore(Long skuId, int quantity, String orderNo, String remark) {
        if (skuId == null || skuId <= 0 || quantity < 1) {
            return false;
        }
        Long exists = inventoryLogMapper.selectCount(new LambdaQueryWrapper<InventoryLog>()
                .eq(InventoryLog::getBizType, BIZ_ORDER)
                .eq(InventoryLog::getBizNo, orderNo)
                .eq(InventoryLog::getSkuId, skuId)
                .eq(InventoryLog::getType, 4));
        if (exists != null && exists > 0) {
            return false;
        }
        Inventory inventory = inventoryMapper.lockBySkuId(skuId);
        if (inventory == null) {
            return false;
        }
        int before = inventory.getStock() == null ? 0 : inventory.getStock();
        int after = before + quantity;
        inventoryMapper.updateStock(skuId, after);
        writeLog(inventory.getProductId(), skuId, 4, quantity, before, after,
                BIZ_ORDER, orderNo, "SYSTEM", remark == null ? "取消订单返还" : remark);
        syncProductStock(inventory.getProductId());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long skuId, int changeQty, int type, String remark, String operator) {
        if (changeQty == 0) {
            throw new BizException("变动数量不能为 0");
        }
        if (type < 2 || type > 6) {
            throw new BizException("库存变动类型不正确");
        }
        Inventory inventory = inventoryMapper.lockBySkuId(skuId);
        if (inventory == null) {
            throw new BizException("库存记录不存在");
        }
        int before = inventory.getStock() == null ? 0 : inventory.getStock();
        int after = before + changeQty;
        if (after < 0) {
            throw new BizException("调整后库存不能为负数");
        }
        inventoryMapper.updateStock(skuId, after);
        String bizNo = "ADJ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
        writeLog(inventory.getProductId(), skuId, type, changeQty, before, after,
                BIZ_MANUAL, bizNo, operator, remark);
        syncProductStock(inventory.getProductId());
    }

    @Override
    public void syncProductStock(Long productId) {
        List<Inventory> rows = inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getProductId, productId));
        int total = rows.stream().mapToInt(r -> r.getStock() == null ? 0 : r.getStock()).sum();
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getTotalStock, total)
                .set(Product::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public PageResult<Map<String, Object>> ledger(String keyword, Boolean lowStock, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        String kw = keyword == null ? "" : keyword.trim();

        LambdaQueryWrapper<Inventory> query = new LambdaQueryWrapper<Inventory>()
                .le(Boolean.TRUE.equals(lowStock), Inventory::getStock, 10)
                .orderByAsc(Inventory::getStock)
                .orderByDesc(Inventory::getUpdatedAt);

        if (StringUtils.hasText(kw)) {
            List<Long> productIds = productMapper.selectList(new LambdaQueryWrapper<Product>()
                            .like(Product::getName, kw))
                    .stream().map(Product::getId).toList();
            List<Long> skuIds = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                            .like(ProductSku::getCode, kw)
                            .or().like(ProductSku::getSpecText, kw))
                    .stream().map(ProductSku::getId).toList();
            if (productIds.isEmpty() && skuIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, current, pageSize);
            }
            query.and(w -> {
                if (!productIds.isEmpty()) {
                    w.in(Inventory::getProductId, productIds);
                }
                if (!skuIds.isEmpty()) {
                    if (!productIds.isEmpty()) {
                        w.or();
                    }
                    w.in(Inventory::getSkuId, skuIds);
                }
            });
        }

        Page<Inventory> result = inventoryMapper.selectPage(new Page<>(current, pageSize), query);
        Map<Long, Product> productMap = loadProducts(result.getRecords());
        Map<Long, ProductSku> skuMap = loadSkus(result.getRecords());
        List<Map<String, Object>> list = result.getRecords().stream().map(row -> {
            Product product = productMap.get(row.getProductId());
            ProductSku sku = skuMap.get(row.getSkuId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("skuId", row.getSkuId());
            item.put("productId", row.getProductId());
            item.put("productName", product == null ? "" : product.getName());
            item.put("coverImage", product == null ? "" : product.getCoverImage());
            item.put("productStatus", product == null ? 0 : product.getStatus());
            item.put("specText", sku == null ? "" : sku.getSpecText());
            item.put("price", sku == null ? null : sku.getPrice());
            item.put("code", sku == null ? "" : sku.getCode());
            item.put("stock", row.getStock());
            item.put("lockedStock", row.getLockedStock());
            item.put("updatedAt", row.getUpdatedAt());
            return item;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public PageResult<Map<String, Object>> logs(Long skuId, Integer type, String startTime, String endTime,
                                                 long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        LocalDateTime start = parseTime(startTime);
        LocalDateTime end = parseTime(endTime);

        Page<InventoryLog> result = inventoryLogMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<InventoryLog>()
                        .eq(skuId != null && skuId > 0, InventoryLog::getSkuId, skuId)
                        .eq(type != null, InventoryLog::getType, type)
                        .ge(start != null, InventoryLog::getCreatedAt, start)
                        .le(end != null, InventoryLog::getCreatedAt, end)
                        .orderByDesc(InventoryLog::getCreatedAt)
                        .orderByDesc(InventoryLog::getId));

        Map<Long, Product> productMap = new LinkedHashMap<>();
        Map<Long, ProductSku> skuMap = new LinkedHashMap<>();
        List<Long> productIds = result.getRecords().stream().map(InventoryLog::getProductId).distinct().toList();
        List<Long> skuIds = result.getRecords().stream().map(InventoryLog::getSkuId).distinct().toList();
        if (!productIds.isEmpty()) {
            productMap = productMapper.selectBatchIds(productIds).stream()
                    .collect(Collectors.toMap(Product::getId, p -> p));
        }
        if (!skuIds.isEmpty()) {
            skuMap = productSkuMapper.selectBatchIds(skuIds).stream()
                    .collect(Collectors.toMap(ProductSku::getId, s -> s));
        }

        Map<Long, Product> finalProductMap = productMap;
        Map<Long, ProductSku> finalSkuMap = skuMap;
        List<Map<String, Object>> list = result.getRecords().stream().map(log -> {
            Product product = finalProductMap.get(log.getProductId());
            ProductSku sku = finalSkuMap.get(log.getSkuId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", log.getId());
            item.put("productId", log.getProductId());
            item.put("skuId", log.getSkuId());
            item.put("productName", product == null ? "" : product.getName());
            item.put("specText", sku == null ? "" : sku.getSpecText());
            item.put("type", log.getType());
            item.put("changeQty", log.getChangeQty());
            item.put("beforeStock", log.getBeforeStock());
            item.put("afterStock", log.getAfterStock());
            item.put("bizType", log.getBizType());
            item.put("bizNo", log.getBizNo());
            item.put("operator", log.getOperator());
            item.put("remark", log.getRemark());
            item.put("createdAt", log.getCreatedAt());
            return item;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    private Map<Long, Product> loadProducts(List<Inventory> rows) {
        List<Long> ids = rows.stream().map(Inventory::getProductId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return productMapper.selectBatchIds(ids).stream().collect(Collectors.toMap(Product::getId, p -> p));
    }

    private Map<Long, ProductSku> loadSkus(List<Inventory> rows) {
        List<Long> ids = rows.stream().map(Inventory::getSkuId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return productSkuMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ProductSku::getId, s -> s));
    }

    private void writeLog(Long productId, Long skuId, int type, int changeQty, int before, int after,
                          String bizType, String bizNo, String operator, String remark) {
        InventoryLog log = new InventoryLog();
        log.setProductId(productId);
        log.setSkuId(skuId);
        log.setType(type);
        log.setChangeQty(changeQty);
        log.setBeforeStock(before);
        log.setAfterStock(after);
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setOperator(operator == null ? "" : operator);
        log.setRemark(remark == null ? "" : remark);
        log.setCreatedAt(LocalDateTime.now());
        inventoryLogMapper.insert(log);
    }

    private String describe(Product product, ProductSku sku) {
        String name = product == null ? "商品" : product.getName();
        String spec = sku == null || !StringUtils.hasText(sku.getSpecText()) ? "" : "（" + sku.getSpecText() + "）";
        return "商品「" + name + spec + "」";
    }

    private LocalDateTime parseTime(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String v = value.trim().replace('T', ' ');
        if (v.length() == 10) {
            v = v + " 00:00:00";
        }
        try {
            return LocalDateTime.parse(v, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            return null;
        }
    }
}
