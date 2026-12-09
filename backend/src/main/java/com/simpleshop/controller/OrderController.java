package com.simpleshop.controller;

import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.common.ratelimit.RateLimit;
import com.simpleshop.common.ratelimit.RateLimitScope;
import com.simpleshop.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @RateLimit(name = "order-create", permits = 20, windowSeconds = 60, scope = RateLimitScope.USER)
    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody OrderService.CreateRequest request) {
        String orderNo = orderService.create(UserContext.userId(), request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", orderNo);
        return Result.ok(data);
    }

    @PostMapping("/preview")
    public Result<Map<String, Object>> preview(@RequestBody OrderService.CreateRequest request) {
        return Result.ok(orderService.preview(UserContext.userId(), request));
    }

    @GetMapping
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) Integer status,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        return Result.ok(orderService.list(UserContext.userId(), status, page, size));
    }

    @GetMapping("/{orderNo}")
    public Result<Map<String, Object>> detail(@PathVariable String orderNo) {
        return Result.ok(orderService.detail(UserContext.userId(), orderNo));
    }

    @PostMapping("/{orderNo}/cancel")
    public Result<Void> cancel(@PathVariable String orderNo,
                               @RequestBody(required = false) OrderService.CancelRequest request) {
        orderService.cancel(UserContext.userId(), orderNo, request == null ? null : request.getReason());
        return Result.ok();
    }

    @PostMapping("/{orderNo}/cancel-request")
    public Result<Void> applyCancel(@PathVariable String orderNo,
                                    @RequestBody(required = false) OrderService.CancelRequest request) {
        orderService.applyCancel(UserContext.userId(), orderNo, request == null ? null : request.getReason());
        return Result.ok();
    }

    @PutMapping("/{orderNo}/address")
    public Result<Void> updateAddress(@PathVariable String orderNo,
                                      @RequestBody OrderService.AddressChangeRequest request) {
        orderService.updateAddress(UserContext.userId(), orderNo, request);
        return Result.ok();
    }

    @PostMapping("/{orderNo}/proof")
    public Result<Void> uploadProof(@PathVariable String orderNo,
                                    @RequestBody OrderService.ProofRequest request) {
        if (request == null) {
            throw new BizException("请先上传付款凭证");
        }
        orderService.uploadProof(UserContext.userId(), orderNo, request.getProofUrl());
        return Result.ok();
    }

    @PostMapping("/{orderNo}/notify-paid")
    public Result<Void> notifyPaid(@PathVariable String orderNo) {
        orderService.notifyPaid(UserContext.userId(), orderNo);
        return Result.ok();
    }

    @PostMapping("/{orderNo}/confirm-receipt")
    public Result<Void> confirmReceipt(@PathVariable String orderNo) {
        orderService.confirmReceipt(UserContext.userId(), orderNo);
        return Result.ok();
    }
}
