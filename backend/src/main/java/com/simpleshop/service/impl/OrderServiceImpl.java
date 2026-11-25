package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Order;
import com.simpleshop.entity.OrderItem;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ShopSetting;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.OrderMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ShopSettingMapper;
import com.simpleshop.mapper.UserAddressMapper;
import com.simpleshop.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    private static final DateTimeFormatter ORDER_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private static final int SETTING_ID = 1;

    private final OrderMapper orderMapper;

    private final OrderItemMapper orderItemMapper;

    private final ProductMapper productMapper;

    private final UserAddressMapper addressMapper;

    private final ShopSettingMapper settingMapper;

    private final ObjectMapper objectMapper;

    private final TransactionTemplate transactionTemplate;

    public OrderServiceImpl(OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                            ProductMapper productMapper, UserAddressMapper addressMapper,
                            ShopSettingMapper settingMapper, ObjectMapper objectMapper,
                            TransactionTemplate transactionTemplate) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.addressMapper = addressMapper;
        this.settingMapper = settingMapper;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String create(Long userId, CreateRequest request) {
        if (request == null || request.getProductId() == null) {
            throw new BizException("请选择商品");
        }
        int quantity = request.getQuantity() == null ? 1 : request.getQuantity();
        if (quantity < 1) {
            throw new BizException("购买数量不正确");
        }
        if (request.getAddressId() == null) {
            throw new BizException("请选择收货地址");
        }

        int affected = productMapper.deductStock(request.getProductId(), quantity);
        if (affected == 0) {
            throw new BizException("库存不足");
        }

        Product product = productMapper.selectById(request.getProductId());
        if (product == null) {
            throw new BizException("商品不存在");
        }

        UserAddress address = addressMapper.selectById(request.getAddressId());
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException("收货地址不存在");
        }

        ShopSetting setting = settingMapper.selectById(SETTING_ID);
        int payTimeoutMinutes = setting != null && setting.getPayTimeoutMinutes() != null
                ? setting.getPayTimeoutMinutes() : 30;

        BigDecimal price = product.getPrice();
        BigDecimal goodsAmount = price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal freightAmount = calcFreight(setting, goodsAmount);
        BigDecimal payAmount = goodsAmount.add(freightAmount).setScale(2, RoundingMode.HALF_UP);

        LocalDateTime now = LocalDateTime.now();
        Order order = new Order();
        order.setOrderNo(generateOrderNo());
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

        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setProductImage(product.getCoverImage() == null ? "" : product.getCoverImage());
        item.setSpecText(request.getSpecText() == null ? "" : request.getSpecText().trim());
        item.setPrice(price);
        item.setQuantity(quantity);
        item.setSubtotal(goodsAmount);
        item.setCreatedAt(now);
        orderItemMapper.insert(item);

        return order.getOrderNo();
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
    }

    @Scheduled(cron = "0 * * * * ?")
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
        List<OrderItem> items = itemsOfOrder(orderId);
        for (OrderItem item : items) {
            productMapper.restoreStock(item.getProductId(), item.getQuantity());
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

    private String generateOrderNo() {
        String prefix = LocalDateTime.now().format(ORDER_NO_FORMAT);
        int random = ThreadLocalRandom.current().nextInt(1_000_000);
        return prefix + String.format("%06d", random);
    }
}
