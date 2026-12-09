package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.CartItem;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.Order;
import com.simpleshop.entity.OrderItem;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.entity.ShopSetting;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.mapper.CartItemMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.OrderMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.mapper.ShopSettingMapper;
import com.simpleshop.mapper.UserAddressMapper;
import com.simpleshop.service.InventoryService;
import com.simpleshop.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Slf4j
@Service
public class OrderServiceImpl implements OrderService {

    private static final DateTimeFormatter ORDER_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /**
     * 订单号冲突时的最大尝试次数（含首次）。
     */
    private static final int ORDER_NO_RETRY_TIMES = 3;

    private static final int SETTING_ID = 1;

    private final OrderMapper orderMapper;

    private final OrderItemMapper orderItemMapper;

    private final ProductMapper productMapper;

    private final ProductSkuMapper productSkuMapper;

    private final InventoryMapper inventoryMapper;

    private final CartItemMapper cartItemMapper;

    private final InventoryService inventoryService;

    private final UserAddressMapper addressMapper;

    private final ShopSettingMapper settingMapper;

    private final ObjectMapper objectMapper;

    private final TransactionTemplate transactionTemplate;

    public OrderServiceImpl(OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                            ProductMapper productMapper, ProductSkuMapper productSkuMapper,
                            InventoryMapper inventoryMapper, CartItemMapper cartItemMapper,
                            InventoryService inventoryService, UserAddressMapper addressMapper,
                            ShopSettingMapper settingMapper, ObjectMapper objectMapper,
                            TransactionTemplate transactionTemplate) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.inventoryMapper = inventoryMapper;
        this.cartItemMapper = cartItemMapper;
        this.inventoryService = inventoryService;
        this.addressMapper = addressMapper;
        this.settingMapper = settingMapper;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String create(Long userId, CreateRequest request) {
        if (request == null) {
            throw new BizException("请填写订单信息");
        }
        if (request.getAddressId() == null) {
            throw new BizException("请选择收货地址");
        }
        List<ResolvedItem> items = resolveItems(userId, request);
        if (items.isEmpty()) {
            throw new BizException("请选择商品");
        }

        UserAddress address = addressMapper.selectById(request.getAddressId());
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException("收货地址不存在");
        }

        ShopSetting setting = settingMapper.selectById(SETTING_ID);
        int payTimeoutMinutes = setting != null && setting.getPayTimeoutMinutes() != null
                ? setting.getPayTimeoutMinutes() : 30;

        BigDecimal goodsAmount = items.stream()
                .map(item -> item.sku.getPrice().multiply(BigDecimal.valueOf(item.quantity)))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal freightAmount = calcFreight(setting, goodsAmount);
        BigDecimal payAmount = goodsAmount.add(freightAmount).setScale(2, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();

        // 订单号由「秒级时间戳 + 6 位随机数」组成，同秒内理论上可能碰撞。
        // 唯一键冲突会让事务整体回滚，无法在事务内换号，因此在事务外重新生成订单号后重试。
        for (int attempt = 1; attempt <= ORDER_NO_RETRY_TIMES; attempt++) {
            String orderNo = generateOrderNo();
            try {
                transactionTemplate.executeWithoutResult(status -> persistOrder(
                        userId, request, items, address, payTimeoutMinutes,
                        goodsAmount, freightAmount, payAmount, now, orderNo));
                log.info("订单 {} 创建成功 user={} amount={} items={}",
                        orderNo, userId, payAmount, items.size());
                return orderNo;
            } catch (DuplicateKeyException e) {
                if (!isOrderNoConflict(e)) {
                    throw e;
                }
                log.warn("订单号冲突，第 {} 次重试 orderNo={}", attempt, orderNo);
            }
        }
        throw new BizException("下单人数过多，请稍后重试");
    }

    /**
     * 事务内写入订单主表、扣减库存、写入订单明细并清理购物车。
     */
    private void persistOrder(Long userId, CreateRequest request, List<ResolvedItem> items,
                              UserAddress address, int payTimeoutMinutes, BigDecimal goodsAmount,
                              BigDecimal freightAmount, BigDecimal payAmount, LocalDateTime now,
                              String orderNo) {
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setStatus(0);
        order.setGoodsAmount(goodsAmount);
        order.setFreightAmount(freightAmount);
        order.setPayAmount(payAmount);
        order.setReceiverName(address.getReceiverName());
        order.setReceiverPhone(address.getReceiverPhone());
        order.setReceiverProvince(address.getProvince() == null ? "" : address.getProvince());
        order.setReceiverCity(address.getCity() == null ? "" : address.getCity());
        order.setReceiverDistrict(address.getDistrict() == null ? "" : address.getDistrict());
        order.setReceiverDetail(address.getDetail());
        order.setRemark(request.getRemark() == null ? "" : request.getRemark().trim());
        order.setAdminRemark("");
        order.setPayMethod("OFFLINE");
        order.setProofUrl("");
        order.setProofRejectReason("");
        order.setTrackingCompany("");
        order.setTrackingNo("");
        order.setCancelReason("");
        order.setPayExpireAt(now.plusMinutes(payTimeoutMinutes));
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        orderMapper.insert(order);

        for (ResolvedItem item : items) {
            inventoryService.deduct(item.sku.getId(), item.quantity, order.getOrderNo());
            OrderItem orderItem = new OrderItem();
            orderItem.setOrderId(order.getId());
            orderItem.setProductId(item.product.getId());
            orderItem.setSkuId(item.sku.getId());
            orderItem.setProductName(item.product.getName());
            orderItem.setProductImage(item.product.getCoverImage() == null ? "" : item.product.getCoverImage());
            orderItem.setSpecText(item.sku.getSpecText() == null ? "" : item.sku.getSpecText());
            orderItem.setPrice(item.sku.getPrice());
            orderItem.setQuantity(item.quantity);
            orderItem.setSubtotal(item.sku.getPrice().multiply(BigDecimal.valueOf(item.quantity))
                    .setScale(2, RoundingMode.HALF_UP));
            orderItem.setCreatedAt(now);
            orderItemMapper.insert(orderItem);
        }

        if (request.getCartItemIds() != null && !request.getCartItemIds().isEmpty()) {
            cartItemMapper.delete(new LambdaQueryWrapper<CartItem>()
                    .eq(CartItem::getUserId, userId)
                    .in(CartItem::getId, request.getCartItemIds()));
        }
    }

    /**
     * 仅当唯一键冲突来自订单号时才重试；库存流水等其他唯一键冲突直接抛出。
     */
    private static boolean isOrderNoConflict(DuplicateKeyException e) {
        Throwable cause = e.getMostSpecificCause();
        return cause != null && cause.getMessage() != null
                && cause.getMessage().contains("uk_order_no");
    }

    @Override
    public Map<String, Object> preview(Long userId, CreateRequest request) {
        List<ResolvedItem> items = resolveItems(userId, request);
        if (items.isEmpty()) {
            throw new BizException("请选择商品");
        }
        ShopSetting setting = settingMapper.selectById(SETTING_ID);
        BigDecimal goodsAmount = items.stream()
                .map(item -> item.sku.getPrice().multiply(BigDecimal.valueOf(item.quantity)))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal freightAmount = calcFreight(setting, goodsAmount);
        BigDecimal payAmount = goodsAmount.add(freightAmount).setScale(2, RoundingMode.HALF_UP);

        List<Map<String, Object>> rows = new ArrayList<>();
        boolean available = true;
        for (ResolvedItem item : items) {
            boolean ok = item.stock >= item.quantity;
            available = available && ok;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("skuId", item.sku.getId());
            row.put("productId", item.product.getId());
            row.put("productName", item.product.getName());
            row.put("coverImage", item.product.getCoverImage());
            row.put("specText", item.sku.getSpecText());
            row.put("price", item.sku.getPrice());
            row.put("quantity", item.quantity);
            row.put("stock", item.stock);
            row.put("subtotal", item.sku.getPrice().multiply(BigDecimal.valueOf(item.quantity))
                    .setScale(2, RoundingMode.HALF_UP));
            row.put("available", ok);
            rows.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", rows);
        data.put("goodsAmount", goodsAmount);
        data.put("freightAmount", freightAmount);
        data.put("payAmount", payAmount);
        data.put("available", available);
        return data;
    }

    private List<ResolvedItem> resolveItems(Long userId, CreateRequest request) {
        if (request == null) {
            throw new BizException("请选择商品");
        }
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        if (request.getCartItemIds() != null && !request.getCartItemIds().isEmpty()) {
            List<CartItem> cartItems = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                    .eq(CartItem::getUserId, userId)
                    .in(CartItem::getId, request.getCartItemIds()));
            long distinctIds = request.getCartItemIds().stream().filter(id -> id != null).distinct().count();
            if (cartItems.size() != distinctIds) {
                throw new BizException("购物车商品已变化，请刷新后重试");
            }
            for (CartItem cartItem : cartItems) {
                quantities.merge(cartItem.getSkuId(),
                        cartItem.getQuantity() == null ? 1 : cartItem.getQuantity(), Integer::sum);
            }
        }
        if (request.getItems() != null) {
            for (OrderService.Item item : request.getItems()) {
                if (item == null || item.getSkuId() == null) {
                    continue;
                }
                quantities.merge(item.getSkuId(),
                        item.getQuantity() == null ? 1 : item.getQuantity(), Integer::sum);
            }
        }
        if (quantities.isEmpty() && request.getProductId() != null) {
            Long skuId = request.getSkuId();
            if (skuId == null) {
                ProductSku first = productSkuMapper.selectOne(new LambdaQueryWrapper<ProductSku>()
                        .eq(ProductSku::getProductId, request.getProductId())
                        .eq(ProductSku::getStatus, 1)
                        .orderByAsc(ProductSku::getSort)
                        .orderByAsc(ProductSku::getId)
                        .last("LIMIT 1"));
                skuId = first == null ? null : first.getId();
            }
            if (skuId == null) {
                throw new BizException("商品规格不存在");
            }
            quantities.put(skuId, request.getQuantity() == null ? 1 : request.getQuantity());
        }

        List<ResolvedItem> result = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            int quantity = entry.getValue() == null ? 0 : entry.getValue();
            if (quantity < 1 || quantity > 99) {
                throw new BizException("购买数量需在 1-99 之间");
            }
            ProductSku sku = productSkuMapper.selectById(entry.getKey());
            if (sku == null || sku.getStatus() == null || sku.getStatus() != 1) {
                throw new BizException("商品规格已失效，请重新选择");
            }
            Product product = productMapper.selectById(sku.getProductId());
            if (product == null || product.getStatus() == null || product.getStatus() != 1) {
                throw new BizException("商品已下架");
            }
            Inventory inventory = inventoryMapper.selectBySkuId(sku.getId());
            int stock = inventory == null || inventory.getStock() == null ? 0 : inventory.getStock();
            result.add(new ResolvedItem(sku, product, quantity, stock));
        }
        result.sort(Comparator.comparing(item -> item.sku.getId()));
        return result;
    }

    @Override
    public PageResult<Map<String, Object>> list(Long userId, Integer status, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;

        Page<Order> result = orderMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId)
                        .eq(status != null, Order::getStatus, status)
                        .orderByDesc(Order::getCreatedAt));

        List<Long> orderIds = result.getRecords().stream().map(Order::getId).toList();
        Map<Long, List<OrderItem>> itemMap = itemsByOrderIds(orderIds);

        List<Map<String, Object>> list = result.getRecords().stream().map(order -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", order.getId());
            item.put("orderNo", order.getOrderNo());
            item.put("status", order.getStatus());
            item.put("goodsAmount", order.getGoodsAmount());
            item.put("freightAmount", order.getFreightAmount());
            item.put("payAmount", order.getPayAmount());
            item.put("createdAt", order.getCreatedAt());
            item.put("payExpireAt", order.getPayExpireAt());
            item.put("trackingCompany", order.getTrackingCompany());
            item.put("trackingNo", order.getTrackingNo());
            item.put("shippedAt", order.getShippedAt());
            item.put("cancelRequestedAt", order.getCancelRequestedAt());
            item.put("cancelRequestReason", order.getCancelRequestReason());
            item.put("items", toItemMaps(itemMap.get(order.getId())));
            return item;
        }).toList();

        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public Map<String, Object> detail(Long userId, String orderNo) {
        Order order = getOwned(userId, orderNo);
        Map<String, Object> data = toOrderMap(order);
        data.put("items", toItemMaps(itemsOfOrder(order.getId())));
        return data;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long userId, String orderNo, String reason) {
        Order order = getOwned(userId, orderNo);
        if (order.getStatus() == null || (order.getStatus() != 0 && order.getStatus() != 1)) {
            throw new BizException("当前订单状态不可取消");
        }
        LocalDateTime now = LocalDateTime.now();
        String cancelReason = StringUtils.hasText(reason) ? reason.trim() : "用户取消";
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .in(Order::getStatus, 0, 1)
                .set(Order::getStatus, 5)
                .set(Order::getCancelReason, cancelReason)
                .set(Order::getCancelledAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("订单状态已变化，请刷新后重试");
        }
        restoreStock(order.getId());
        log.info("订单 {} 用户取消成功 status 0/1->5 user={}", orderNo, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyCancel(Long userId, String orderNo, String reason) {
        Order order = getOwned(userId, orderNo);
        if (order.getStatus() == null || order.getStatus() != 2) {
            throw new BizException("仅待发货订单可申请取消，当前状态请直接取消或联系店主");
        }
        String text = StringUtils.hasText(reason) ? reason.trim() : "用户申请取消";
        if (text.length() > 100) {
            text = text.substring(0, 100);
        }
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 2)
                .isNull(Order::getCancelRequestedAt)
                .set(Order::getCancelRequestedAt, now)
                .set(Order::getCancelRequestReason, text)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("已提交过取消申请，请等待店主处理");
        }
        log.info("订单 {} 用户申请取消 user={}", orderNo, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAddress(Long userId, String orderNo, AddressChangeRequest request) {
        Order order = getOwned(userId, orderNo);
        if (order.getStatus() != null && order.getStatus() >= 3) {
            throw new BizException("已发货订单不能修改收货地址");
        }
        if (request == null || request.getAddressId() == null) {
            throw new BizException("请选择收货地址");
        }
        UserAddress address = addressMapper.selectById(request.getAddressId());
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException("收货地址不存在");
        }

        String receiverName = StringUtils.hasText(request.getReceiverName())
                ? request.getReceiverName().trim() : address.getReceiverName();
        String receiverPhone = StringUtils.hasText(request.getReceiverPhone())
                ? request.getReceiverPhone().trim() : address.getReceiverPhone();
        String province = StringUtils.hasText(request.getProvince()) ? request.getProvince().trim()
                : (address.getProvince() == null ? "" : address.getProvince());
        String city = StringUtils.hasText(request.getCity()) ? request.getCity().trim()
                : (address.getCity() == null ? "" : address.getCity());
        String district = StringUtils.hasText(request.getDistrict()) ? request.getDistrict().trim()
                : (address.getDistrict() == null ? "" : address.getDistrict());
        String detail = StringUtils.hasText(request.getDetail()) ? request.getDetail().trim()
                : address.getDetail();

        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .lt(Order::getStatus, 3)
                .set(Order::getReceiverName, receiverName)
                .set(Order::getReceiverPhone, receiverPhone)
                .set(Order::getReceiverProvince, province)
                .set(Order::getReceiverCity, city)
                .set(Order::getReceiverDistrict, district)
                .set(Order::getReceiverDetail, detail)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("订单状态已变化，请刷新后重试");
        }

        if (Boolean.TRUE.equals(request.getSyncAddressBook())) {
            address.setReceiverName(receiverName);
            address.setReceiverPhone(receiverPhone);
            address.setProvince(province);
            address.setCity(city);
            address.setDistrict(district);
            address.setDetail(detail);
            address.setUpdatedAt(now);
            addressMapper.updateById(address);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void uploadProof(Long userId, String orderNo, String proofUrl) {
        if (!StringUtils.hasText(proofUrl)) {
            throw new BizException("请先上传付款凭证");
        }
        Order order = getOwned(userId, orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .in(Order::getStatus, 0, 1)
                .set(Order::getStatus, 1)
                .set(Order::getProofUrl, proofUrl.trim())
                .set(Order::getProofUploadedAt, now)
                .set(Order::getProofRejectReason, "")
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("订单状态已变化，请刷新后重试");
        }
        log.info("订单 {} 上传付款凭证 status 0/1->1 user={}", orderNo, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void notifyPaid(Long userId, String orderNo) {
        Order order = getOwned(userId, orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 0)
                .set(Order::getStatus, 1)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("订单状态已变化，请刷新后重试");
        }
        log.info("订单 {} 用户通知已付款 status 0->1 user={}", orderNo, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReceipt(Long userId, String orderNo) {
        Order order = getOwned(userId, orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 3)
                .set(Order::getStatus, 4)
                .set(Order::getCompletedAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("当前订单状态不可确认收货");
        }
        log.info("订单 {} 用户确认收货 status 3->4 user={}", orderNo, userId);
    }

    @Scheduled(cron = "0 * * * * ?")
    @SchedulerLock(name = "autoCancelExpiredOrders", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void autoCancelExpiredOrders() {
        LocalDateTime now = LocalDateTime.now();
        List<Order> expired = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, 0)
                .lt(Order::getPayExpireAt, now)
                .last("LIMIT 200"));
        for (Order order : expired) {
            try {
                Boolean done = transactionTemplate.execute(status -> cancelExpiredOrder(order.getId(), now));
                if (Boolean.TRUE.equals(done)) {
                    log.info("订单 {} 超时未付款，已自动取消并返还库存", order.getOrderNo());
                }
            } catch (Exception e) {
                log.error("自动取消超时订单失败：{}", order.getOrderNo(), e);
            }
        }
    }

    @Scheduled(cron = "0 * * * * ?")
    @SchedulerLock(name = "autoCompleteShippedOrders", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void autoCompleteShippedOrders() {
        ShopSetting setting = settingMapper.selectById(SETTING_ID);
        int days = setting != null && setting.getAutoCompleteDays() != null && setting.getAutoCompleteDays() > 0
                ? setting.getAutoCompleteDays() : 10;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime threshold = now.minusDays(days);
        List<Order> shipped = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, 3)
                .isNotNull(Order::getShippedAt)
                .le(Order::getShippedAt, threshold)
                .last("LIMIT 200"));
        for (Order order : shipped) {
            int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getId, order.getId())
                    .eq(Order::getStatus, 3)
                    .set(Order::getStatus, 4)
                    .set(Order::getCompletedAt, now)
                    .set(Order::getUpdatedAt, now));
            if (affected > 0) {
                log.info("订单 {} 发货已超过 {} 天，已自动确认收货", order.getOrderNo(), days);
            }
        }
    }

    private boolean cancelExpiredOrder(Long orderId, LocalDateTime now) {
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 0)
                .lt(Order::getPayExpireAt, now)
                .set(Order::getStatus, 5)
                .set(Order::getCancelReason, "超时未付款")
                .set(Order::getCancelledAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            return false;
        }
        restoreStock(orderId);
        return true;
    }

    private void restoreStock(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        String orderNo = order == null ? String.valueOf(orderId) : order.getOrderNo();
        for (OrderItem item : itemsOfOrder(orderId)) {
            Long skuId = item.getSkuId();
            if (skuId == null || skuId <= 0) {
                ProductSku sku = productSkuMapper.selectOne(new LambdaQueryWrapper<ProductSku>()
                        .eq(ProductSku::getProductId, item.getProductId())
                        .orderByAsc(ProductSku::getSort)
                        .orderByAsc(ProductSku::getId)
                        .last("LIMIT 1"));
                skuId = sku == null ? null : sku.getId();
            }
            inventoryService.restore(skuId, item.getQuantity(), orderNo, "取消订单返还");
        }
    }

    private Order getOwned(Long userId, String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BizException("订单不存在");
        }
        return order;
    }

    private List<OrderItem> itemsOfOrder(Long orderId) {
        return orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .orderByAsc(OrderItem::getId));
    }

    private Map<Long, List<OrderItem>> itemsByOrderIds(List<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderId, orderIds)
                .orderByAsc(OrderItem::getId));
        return items.stream().collect(Collectors.groupingBy(OrderItem::getOrderId));
    }

    private List<Map<String, Object>> toItemMaps(List<OrderItem> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream().map(item -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", item.getId());
            map.put("productId", item.getProductId());
            map.put("skuId", item.getSkuId());
            map.put("productName", item.getProductName());
            map.put("productImage", item.getProductImage());
            map.put("specText", item.getSpecText());
            map.put("price", item.getPrice());
            map.put("quantity", item.getQuantity());
            map.put("subtotal", item.getSubtotal());
            return map;
        }).toList();
    }

    private Map<String, Object> toOrderMap(Order order) {
        return objectMapper.convertValue(order, new TypeReference<LinkedHashMap<String, Object>>() {
        });
    }

    private BigDecimal calcFreight(ShopSetting setting, BigDecimal goodsAmount) {
        BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (setting == null || setting.getFreightType() == null) {
            return zero;
        }
        BigDecimal fixed = setting.getFreightFixed() == null ? BigDecimal.ZERO : setting.getFreightFixed();
        BigDecimal threshold = setting.getFreightFreeThreshold() == null
                ? BigDecimal.ZERO : setting.getFreightFreeThreshold();
        return switch (setting.getFreightType()) {
            case 1 -> fixed.setScale(2, RoundingMode.HALF_UP);
            case 2 -> goodsAmount.compareTo(threshold) >= 0 ? zero : fixed.setScale(2, RoundingMode.HALF_UP);
            default -> zero;
        };
    }

    /**
     * 生成订单号：秒级时间戳 + 6 位随机数。同秒碰撞由调用方捕获唯一键冲突后换号重试。
     * 包级可见，便于单元测试注入固定值验证重试分支。
     */
    String generateOrderNo() {
        String prefix = LocalDateTime.now().format(ORDER_NO_FORMAT);
        int random = ThreadLocalRandom.current().nextInt(1_000_000);
        return prefix + String.format("%06d", random);
    }

    private static class ResolvedItem {

        private final ProductSku sku;

        private final Product product;

        private final int quantity;

        private final int stock;

        private ResolvedItem(ProductSku sku, Product product, int quantity, int stock) {
            this.sku = sku;
            this.product = product;
            this.quantity = quantity;
            this.stock = stock;
        }
    }
}
