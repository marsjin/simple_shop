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
import com.simpleshop.entity.ProductSku;
import com.simpleshop.entity.User;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.OrderMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.mapper.UserMapper;
import com.simpleshop.service.AdminOrderService;
import com.simpleshop.service.InventoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AdminOrderServiceImpl implements AdminOrderService {

    private final OrderMapper orderMapper;

    private final OrderItemMapper orderItemMapper;

    private final ProductMapper productMapper;

    private final ProductSkuMapper productSkuMapper;

    private final InventoryService inventoryService;

    private final UserMapper userMapper;

    private final ObjectMapper objectMapper;

    public AdminOrderServiceImpl(OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                                 ProductMapper productMapper, ProductSkuMapper productSkuMapper,
                                 InventoryService inventoryService, UserMapper userMapper,
                                 ObjectMapper objectMapper) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.inventoryService = inventoryService;
        this.userMapper = userMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(Integer status, String keyword, String orderNo,
                                                String startTime, String endTime, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        String kw = keyword == null ? "" : keyword.trim();
        String no = orderNo == null ? "" : orderNo.trim();
        LocalDateTime start = parseTime(startTime);
        LocalDateTime end = parseTime(endTime);

        LambdaQueryWrapper<Order> query = new LambdaQueryWrapper<Order>()
                .eq(status != null, Order::getStatus, status)
                .like(StringUtils.hasText(no), Order::getOrderNo, no)
                .ge(start != null, Order::getCreatedAt, start)
                .le(end != null, Order::getCreatedAt, end)
                .and(StringUtils.hasText(kw), w -> w.like(Order::getOrderNo, kw)
                        .or().like(Order::getReceiverPhone, kw)
                        .or().like(Order::getReceiverName, kw))
                .orderByDesc(Order::getCreatedAt);

        Page<Order> result = orderMapper.selectPage(new Page<>(current, pageSize), query);
        List<Long> orderIds = result.getRecords().stream().map(Order::getId).toList();
        Map<Long, List<OrderItem>> itemMap = itemsByOrderIds(orderIds);

        List<Map<String, Object>> list = result.getRecords().stream().map(order -> {
            Map<String, Object> item = toOrderMap(order);
            item.put("items", toItemMaps(itemMap.get(order.getId())));
            return item;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public Map<String, Object> statusCounts() {
        Map<String, Object> data = new LinkedHashMap<>();
        long total = 0;
        for (int s = 0; s <= 5; s++) {
            long count = orderMapper.selectCount(new LambdaQueryWrapper<Order>().eq(Order::getStatus, s));
            data.put(String.valueOf(s), count);
            total += count;
        }
        data.put("all", total);
        return data;
    }

    @Override
    public Map<String, Object> detail(String orderNo) {
        Order order = getByOrderNo(orderNo);
        Map<String, Object> data = toOrderMap(order);
        data.put("items", toItemMaps(itemsOfOrder(order.getId())));

        User user = userMapper.selectById(order.getUserId());
        if (user != null) {
            Map<String, Object> userInfo = new LinkedHashMap<>();
            userInfo.put("id", user.getId());
            userInfo.put("phone", user.getPhone());
            userInfo.put("nickname", user.getNickname());
            userInfo.put("createdAt", user.getCreatedAt());
            data.put("user", userInfo);
        } else {
            data.put("user", null);
        }
        return data;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPayment(String orderNo) {
        Order order = getByOrderNo(orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 1)
                .set(Order::getStatus, 2)
                .set(Order::getPaidAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("仅待确认收款的订单可执行确认收款");
        }
        for (OrderItem item : itemsOfOrder(order.getId())) {
            productMapper.increaseSales(item.getProductId(), item.getQuantity());
        }
        log.info("后台确认收款 orderNo={} status 1->2", orderNo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectProof(String orderNo, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new BizException("请填写驳回原因");
        }
        Order order = getByOrderNo(orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 1)
                .set(Order::getStatus, 0)
                .set(Order::getProofRejectReason, reason.trim())
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("仅待确认收款的订单可驳回付款凭证");
        }
        log.info("后台驳回付款凭证 orderNo={} reason={} status 1->0", orderNo, reason.trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ship(String orderNo, ShipRequest request) {
        if (request == null || !StringUtils.hasText(request.getTrackingCompany())
                || !StringUtils.hasText(request.getTrackingNo())) {
            throw new BizException("请填写物流公司和物流单号");
        }
        Order order = getByOrderNo(orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, 2)
                .set(Order::getStatus, 3)
                .set(Order::getCancelRequestedAt, null)
                .set(Order::getCancelRequestReason, "")
                .set(Order::getTrackingCompany, request.getTrackingCompany().trim())
                .set(Order::getTrackingNo, request.getTrackingNo().trim())
                .set(Order::getShippedAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("仅待发货的订单可发货");
        }
        log.info("后台发货 orderNo={} status 2->3 tracking={}/{}",
                orderNo, request.getTrackingCompany(), request.getTrackingNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTracking(String orderNo, ShipRequest request) {
        if (request == null || !StringUtils.hasText(request.getTrackingCompany())
                || !StringUtils.hasText(request.getTrackingNo())) {
            throw new BizException("请填写物流公司和物流单号");
        }
        Order order = getByOrderNo(orderNo);
        LocalDateTime now = LocalDateTime.now();
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .in(Order::getStatus, 2, 3)
                .set(Order::getTrackingCompany, request.getTrackingCompany().trim())
                .set(Order::getTrackingNo, request.getTrackingNo().trim())
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("当前订单状态不可修改物流信息");
        }
        log.info("后台修改物流 orderNo={} tracking={}/{}",
                orderNo, request.getTrackingCompany(), request.getTrackingNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(String orderNo, String reason) {
        Order order = getByOrderNo(orderNo);
        LocalDateTime now = LocalDateTime.now();
        String cancelReason = StringUtils.hasText(reason) ? reason.trim() : "管理员取消";
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .in(Order::getStatus, 0, 1, 2)
                .set(Order::getStatus, 5)
                .set(Order::getCancelReason, cancelReason)
                .set(Order::getCancelledAt, now)
                .set(Order::getUpdatedAt, now));
        if (affected == 0) {
            throw new BizException("已发货或已完成的订单不可取消");
        }
        for (OrderItem item : itemsOfOrder(order.getId())) {
            Long skuId = item.getSkuId();
            if (skuId == null || skuId <= 0) {
                ProductSku sku = productSkuMapper.selectOne(new LambdaQueryWrapper<ProductSku>()
                        .eq(ProductSku::getProductId, item.getProductId())
                        .orderByAsc(ProductSku::getSort)
                        .orderByAsc(ProductSku::getId)
                        .last("LIMIT 1"));
                skuId = sku == null ? null : sku.getId();
            }
            inventoryService.restore(skuId, item.getQuantity(), order.getOrderNo(), "管理员取消订单返还");
        }
        log.info("后台取消订单 orderNo={} reason={} status ->5", orderNo, cancelReason);
    }

    @Override
    public void updateRemark(String orderNo, String adminRemark) {
        Order order = getByOrderNo(orderNo);
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .set(Order::getAdminRemark, adminRemark == null ? "" : adminRemark.trim())
                .set(Order::getUpdatedAt, LocalDateTime.now()));
        log.info("后台修改订单备注 orderNo={}", orderNo);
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

    private Order getByOrderNo(String orderNo) {        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        if (order == null) {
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
}
