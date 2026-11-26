package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Order;
import com.simpleshop.entity.OrderItem;
import com.simpleshop.entity.User;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.OrderMapper;
import com.simpleshop.mapper.UserAddressMapper;
import com.simpleshop.mapper.UserMapper;
import com.simpleshop.service.AdminUserService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    private final UserMapper userMapper;

    private final UserAddressMapper addressMapper;

    private final OrderMapper orderMapper;

    private final OrderItemMapper orderItemMapper;

    private final ObjectMapper objectMapper;

    public AdminUserServiceImpl(UserMapper userMapper, UserAddressMapper addressMapper,
                                OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                                ObjectMapper objectMapper) {
        this.userMapper = userMapper;
        this.addressMapper = addressMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<Map<String, Object>> list(String keyword, String startTime, String endTime, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        String kw = keyword == null ? "" : keyword.trim();
        LocalDateTime start = parseTime(startTime);
        LocalDateTime end = parseTime(endTime);

        Page<User> result = userMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<User>()
                        .and(StringUtils.hasText(kw), w -> w.like(User::getPhone, kw)
                                .or().like(User::getNickname, kw))
                        .ge(start != null, User::getCreatedAt, start)
                        .le(end != null, User::getCreatedAt, end)
                        .orderByDesc(User::getCreatedAt));

        List<Long> userIds = result.getRecords().stream().map(User::getId).toList();
        Map<Long, Map<String, Object>> statMap = statByUserIds(userIds);

        List<Map<String, Object>> list = result.getRecords().stream().map(user -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", user.getId());
            item.put("phone", maskPhone(user.getPhone()));
            item.put("nickname", user.getNickname());
            item.put("createdAt", user.getCreatedAt());
            item.put("lastLoginAt", user.getLastLoginAt());

            Map<String, Object> stat = statMap.get(user.getId());
            item.put("orderCount", stat == null ? 0L : stat.get("orderCount"));
            item.put("totalAmount", stat == null
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : stat.get("totalAmount"));
            item.put("lastOrderAt", stat == null ? null : stat.get("lastOrderAt"));
            return item;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    public Map<String, Object> detail(Long id) {
        User user = id == null ? null : userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        Map<String, Object> data = objectMapper.convertValue(user,
                new TypeReference<LinkedHashMap<String, Object>>() {
                });
        data.put("phone", user.getPhone());

        List<UserAddress> addresses = addressMapper.selectList(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, id)
                .orderByDesc(UserAddress::getIsDefault)
                .orderByDesc(UserAddress::getUpdatedAt));
        data.put("addresses", addresses);

        List<Order> orders = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, id)
                .orderByDesc(Order::getCreatedAt)
                .last("LIMIT 20"));
        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        Map<Long, List<OrderItem>> itemMap;
        if (orderIds.isEmpty()) {
            itemMap = Map.of();
        } else {
            itemMap = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                            .in(OrderItem::getOrderId, orderIds)
                            .orderByAsc(OrderItem::getId))
                    .stream().collect(Collectors.groupingBy(OrderItem::getOrderId));
        }
        data.put("orders", orders.stream().map(order -> {
            Map<String, Object> orderMap = objectMapper.convertValue(order,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            orderMap.put("items", itemMap.getOrDefault(order.getId(), List.of()));
            return orderMap;
        }).toList());
        return data;
    }

    @Override
    public void update(Long id, String nickname, Integer status) {
        User user = id == null ? null : userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        boolean changed = false;
        if (StringUtils.hasText(nickname)) {
            String trimmed = nickname.trim();
            if (trimmed.length() > 32) {
                throw new BizException("昵称不能超过 32 个字符");
            }
            user.setNickname(trimmed);
            changed = true;
        }
        if (status != null) {
            if (status != 0 && status != 1) {
                throw new BizException("状态值非法");
            }
            user.setStatus(status);
            changed = true;
        }
        if (!changed) {
            return;
        }
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
    }

    private Map<Long, Map<String, Object>> statByUserIds(List<Long> userIds) {
        Map<Long, Map<String, Object>> statMap = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return statMap;
        }
        List<Map<String, Object>> rows = orderMapper.selectMaps(new QueryWrapper<Order>()
                .select("user_id AS userId",
                        "COUNT(*) AS orderCount",
                        "IFNULL(SUM(CASE WHEN status <> 5 THEN pay_amount ELSE 0 END), 0) AS totalAmount",
                        "MAX(created_at) AS lastOrderAt")
                .in("user_id", userIds)
                .groupBy("user_id"));
        for (Map<String, Object> row : rows) {
            Object userId = row.get("userId");
            if (userId == null) {
                userId = row.get("user_id");
            }
            if (userId == null) {
                continue;
            }
            Object count = row.get("orderCount") == null ? row.get("order_count") : row.get("orderCount");
            Object amount = row.get("totalAmount") == null ? row.get("total_amount") : row.get("totalAmount");
            Object last = row.get("lastOrderAt") == null ? row.get("last_order_at") : row.get("lastOrderAt");

            Map<String, Object> stat = new LinkedHashMap<>();
            stat.put("orderCount", count instanceof Number n ? n.longValue() : 0L);
            stat.put("totalAmount", amount instanceof BigDecimal b
                    ? b.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            stat.put("lastOrderAt", last);
            statMap.put(((Number) userId).longValue(), stat);
        }
        return statMap;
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

    private String maskPhone(String phone) {
        if (phone == null || phone.length() != 11) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
