package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JsonUtil;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.CartItem;
import com.simpleshop.entity.Category;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.OrderItem;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.mapper.CartItemMapper;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.service.AdminProductService;
import com.simpleshop.service.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminProductServiceImpl implements AdminProductService {

    private final ProductMapper productMapper;

    private final CategoryMapper categoryMapper;

    private final OrderItemMapper orderItemMapper;

    private final ProductSkuMapper productSkuMapper;

    private final InventoryMapper inventoryMapper;

    private final CartItemMapper cartItemMapper;

    private final InventoryService inventoryService;

    private final ObjectMapper objectMapper;

    public AdminProductServiceImpl(ProductMapper productMapper, CategoryMapper categoryMapper,
                                   OrderItemMapper orderItemMapper, ProductSkuMapper productSkuMapper,
                                   InventoryMapper inventoryMapper, CartItemMapper cartItemMapper,
                                   InventoryService inventoryService, ObjectMapper objectMapper) {
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
        this.orderItemMapper = orderItemMapper;
        this.productSkuMapper = productSkuMapper;
        this.inventoryMapper = inventoryMapper;
        this.cartItemMapper = cartItemMapper;
        this.inventoryService = inventoryService;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(String keyword, Integer status, Long categoryId, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        String kw = keyword == null ? "" : keyword.trim();

        Page<Product> result = productMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<Product>()
                        .like(StringUtils.hasText(kw), Product::getName, kw)
                        .eq(status != null, Product::getStatus, status)
                        .eq(categoryId != null && categoryId > 0, Product::getCategoryId, categoryId)
                        .orderByDesc(Product::getCreatedAt));

        List<Long> productIds = result.getRecords().stream().map(Product::getId).toList();
        Map<Long, List<Map<String, Object>>> skuMap = skusOf(productIds);
        List<Map<String, Object>> list = result.getRecords().stream()
                .map(p -> toAdminMap(p, skuMap.getOrDefault(p.getId(), List.of())))
                .toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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
        product.setTotalStock(0);
        product.setPrice(BigDecimal.ZERO);
        LocalDateTime now = LocalDateTime.now();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productMapper.insert(product);

        List<SkuForm> skus = normalizeSkus(form);
        for (SkuForm skuForm : skus) {
            ProductSku sku = new ProductSku();
            sku.setProductId(product.getId());
            sku.setSpecText(skuForm.getSpecText().trim());
            sku.setPrice(skuForm.getPrice().setScale(2, RoundingMode.HALF_UP));
            sku.setCode(skuForm.getCode() == null ? "" : skuForm.getCode().trim());
            sku.setStatus(skuForm.getStatus() == null ? 1 : skuForm.getStatus());
            sku.setSort(0);
            sku.setCreatedAt(now);
            sku.setUpdatedAt(now);
            productSkuMapper.insert(sku);
            inventoryService.init(product.getId(), sku.getId(),
                    skuForm.getStock() == null ? 0 : skuForm.getStock(), "ADMIN", "商品创建初始化库存");
        }
        refreshProductSummary(product.getId());
        return toAdminMap(productMapper.selectById(product.getId()),
                skusOf(List.of(product.getId())).getOrDefault(product.getId(), List.of()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long id, ProductForm form) {
        Product product = productMapper.selectById(id);
        if (product == null) {
            throw new BizException("商品不存在");
        }
        validate(form, false);
        applyForm(product, form);
        product.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(product);

        if (form.getSkus() != null && !form.getSkus().isEmpty()) {
            List<SkuForm> incoming = normalizeSkus(form);
            List<ProductSku> existing = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                    .eq(ProductSku::getProductId, id)
                    .orderByAsc(ProductSku::getSort)
                    .orderByAsc(ProductSku::getId));
            Set<Long> keepIds = incoming.stream()
                    .map(SkuForm::getId)
                    .filter(skuId -> skuId != null && skuId > 0)
                    .collect(Collectors.toSet());

            for (ProductSku sku : existing) {
                if (!keepIds.contains(sku.getId())) {
                    removeSku(sku);
                }
            }
            for (SkuForm skuForm : incoming) {
                if (skuForm.getId() != null && skuForm.getId() > 0) {
                    updateSku(skuForm);
                } else {
                    createSku(id, skuForm);
                }
            }
            refreshProductSummary(id);
        }
        return toAdminMap(productMapper.selectById(id),
                skusOf(List.of(id)).getOrDefault(id, List.of()));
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
        Long itemCount = orderItemMapper.selectCount(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getProductId, id));
        if (itemCount != null && itemCount > 0) {
            throw new BizException("该商品已有订单，不能删除，请改为下架");
        }
        productMapper.deleteById(id);
    }

    private void createSku(Long productId, SkuForm skuForm) {
        ProductSku sku = new ProductSku();
        sku.setProductId(productId);
        sku.setSpecText(skuForm.getSpecText().trim());
        sku.setPrice(skuForm.getPrice().setScale(2, RoundingMode.HALF_UP));
        sku.setCode(skuForm.getCode() == null ? "" : skuForm.getCode().trim());
        sku.setStatus(skuForm.getStatus() == null ? 1 : skuForm.getStatus());
        sku.setSort(0);
        LocalDateTime now = LocalDateTime.now();
        sku.setCreatedAt(now);
        sku.setUpdatedAt(now);
        productSkuMapper.insert(sku);
        inventoryService.init(productId, sku.getId(),
                skuForm.getStock() == null ? 0 : skuForm.getStock(), "ADMIN", "新增规格初始化库存");
    }

    private void updateSku(SkuForm skuForm) {
        ProductSku sku = productSkuMapper.selectById(skuForm.getId());
        if (sku == null) {
            throw new BizException("规格不存在，请刷新后重试");
        }
        sku.setSpecText(skuForm.getSpecText().trim());
        sku.setPrice(skuForm.getPrice().setScale(2, RoundingMode.HALF_UP));
        sku.setCode(skuForm.getCode() == null ? "" : skuForm.getCode().trim());
        sku.setStatus(skuForm.getStatus() == null ? 1 : skuForm.getStatus());
        sku.setUpdatedAt(LocalDateTime.now());
        productSkuMapper.updateById(sku);

        int targetStock = skuForm.getStock() == null ? 0 : skuForm.getStock();
        Inventory inventory = inventoryMapper.selectBySkuId(sku.getId());
        int currentStock = inventory == null || inventory.getStock() == null ? 0 : inventory.getStock();
        if (inventory == null) {
            inventoryService.init(sku.getProductId(), sku.getId(), targetStock, "ADMIN", "补充库存记录");
        } else if (targetStock != currentStock) {
            inventoryService.adjust(sku.getId(), targetStock - currentStock, 6, "商品编辑修正库存", "ADMIN");
        }
    }

    private void removeSku(ProductSku sku) {
        Long itemCount = orderItemMapper.selectCount(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getSkuId, sku.getId()));
        if (itemCount != null && itemCount > 0) {
            throw new BizException("规格「" + displaySpec(sku.getSpecText()) + "」已有订单，不能删除");
        }
        Long cartCount = cartItemMapper.selectCount(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getSkuId, sku.getId()));
        if (cartCount != null && cartCount > 0) {
            throw new BizException("规格「" + displaySpec(sku.getSpecText()) + "」仍在用户购物车中，不能删除");
        }
        inventoryMapper.delete(new LambdaQueryWrapper<Inventory>().eq(Inventory::getSkuId, sku.getId()));
        productSkuMapper.deleteById(sku.getId());
    }

    private void refreshProductSummary(Long productId) {
        List<ProductSku> skus = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, productId));
        List<Inventory> inventories = inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getProductId, productId));
        int total = inventories.stream().mapToInt(i -> i.getStock() == null ? 0 : i.getStock()).sum();
        BigDecimal minPrice = skus.stream()
                .map(ProductSku::getPrice)
                .filter(p -> p != null)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        Product product = productMapper.selectById(productId);
        if (product == null) {
            return;
        }
        product.setTotalStock(total);
        product.setPrice(minPrice);
        product.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(product);
    }

    private List<SkuForm> normalizeSkus(ProductForm form) {
        List<SkuForm> raw = form.getSkus();
        if (raw == null || raw.isEmpty()) {
            if (form.getPrice() == null) {
                throw new BizException("请至少设置一个规格并填写价格");
            }
            SkuForm sku = new SkuForm();
            sku.setSpecText("");
            sku.setPrice(form.getPrice());
            sku.setStock(0);
            sku.setStatus(1);
            return List.of(sku);
        }
        Set<String> specs = new HashSet<>();
        List<SkuForm> list = new ArrayList<>();
        for (SkuForm sku : raw) {
            if (sku == null || sku.getPrice() == null) {
                throw new BizException("请填写规格价格");
            }
            if (sku.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException("规格价格不能为负数");
            }
            if (sku.getStock() != null && sku.getStock() < 0) {
                throw new BizException("规格库存不能为负数");
            }
            String spec = sku.getSpecText() == null ? "" : sku.getSpecText().trim();
            if (!specs.add(spec)) {
                throw new BizException("规格「" + displaySpec(spec) + "」重复");
            }
            sku.setSpecText(spec);
            list.add(sku);
        }
        return list;
    }

    private void applyForm(Product product, ProductForm form) {
        if (form.getName() != null) {
            product.setName(form.getName().trim());
        }
        if (form.getCategoryId() != null) {
            product.setCategoryId(form.getCategoryId());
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
        if (form.getCategoryId() != null) {
            Category category = categoryMapper.selectById(form.getCategoryId());
            if (category == null) {
                throw new BizException("商品分类不存在");
            }
            Long children = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                    .eq(Category::getParentId, form.getCategoryId()));
            if (children != null && children > 0) {
                throw new BizException("商品只能绑定最末级分类，请选择叶子分类");
            }
        }
        if (form.getStatus() != null && form.getStatus() != 0 && form.getStatus() != 1) {
            throw new BizException("商品状态不正确");
        }
        if (form.getSpecType() != null && (form.getSpecType() < 0 || form.getSpecType() > 2)) {
            throw new BizException("规格类型不正确");
        }
        if (form.getSkus() != null) {
            for (SkuForm sku : form.getSkus()) {
                if (sku != null && sku.getStatus() != null && sku.getStatus() != 0 && sku.getStatus() != 1) {
                    throw new BizException("规格状态不正确");
                }
            }
        }
    }

    private Map<Long, List<Map<String, Object>>> skusOf(List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        List<ProductSku> skus = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .in(ProductSku::getProductId, productIds)
                .orderByAsc(ProductSku::getSort)
                .orderByAsc(ProductSku::getId));
        List<Long> skuIds = skus.stream().map(ProductSku::getId).toList();
        Map<Long, Integer> stockMap = skuIds.isEmpty() ? Map.of()
                : inventoryMapper.selectList(new LambdaQueryWrapper<Inventory>()
                        .in(Inventory::getSkuId, skuIds))
                .stream()
                .collect(Collectors.toMap(Inventory::getSkuId,
                        i -> i.getStock() == null ? 0 : i.getStock(), (a, b) -> a));
        Map<Long, List<Map<String, Object>>> map = new LinkedHashMap<>();
        for (ProductSku sku : skus) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", sku.getId());
            row.put("specText", sku.getSpecText());
            row.put("price", sku.getPrice());
            row.put("stock", stockMap.getOrDefault(sku.getId(), 0));
            row.put("code", sku.getCode());
            row.put("status", sku.getStatus());
            map.computeIfAbsent(sku.getProductId(), k -> new ArrayList<>()).add(row);
        }
        return map;
    }

    private Map<String, Object> toAdminMap(Product product, List<Map<String, Object>> skus) {
        Map<String, Object> map = objectMapper.convertValue(product,
                new TypeReference<LinkedHashMap<String, Object>>() {
                });
        map.put("images", JsonUtil.toStringList(product.getImages()));
        map.put("specOptions", JsonUtil.toStringList(product.getSpecOptions()));
        map.put("stock", product.getTotalStock());
        map.put("skus", skus);
        return map;
    }

    private String displaySpec(String specText) {
        return StringUtils.hasText(specText) ? specText : "默认规格";
    }
}
