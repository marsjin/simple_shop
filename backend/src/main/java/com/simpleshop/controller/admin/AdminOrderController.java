package com.simpleshop.controller.admin;

import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.service.AdminOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final AdminOrderService adminOrderService;

    public AdminOrderController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    @GetMapping
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) Integer status,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String orderNo,
                                                        @RequestParam(required = false) String startTime,
                                                        @RequestParam(required = false) String endTime,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        return Result.ok(adminOrderService.list(status, keyword, orderNo, startTime, endTime, page, size));
    }

    @GetMapping("/status-counts")
    public Result<Map<String, Object>> statusCounts() {
        return Result.ok(adminOrderService.statusCounts());
    }

    @GetMapping("/{orderNo}")
    public Result<Map<String, Object>> detail(@PathVariable String orderNo) {
        return Result.ok(adminOrderService.detail(orderNo));
    }

    @PostMapping("/{orderNo}/confirm-payment")
    public Result<Void> confirmPayment(@PathVariable String orderNo) {
        adminOrderService.confirmPayment(orderNo);
        return Result.ok();
    }

    @PostMapping("/{orderNo}/reject-proof")
    public Result<Void> rejectProof(@PathVariable String orderNo,
                                    @RequestBody(required = false) AdminOrderService.ReasonRequest request) {
        adminOrderService.rejectProof(orderNo, request == null ? null : request.getReason());
        return Result.ok();
    }

    @PostMapping("/{orderNo}/ship")
    public Result<Void> ship(@PathVariable String orderNo,
                             @RequestBody(required = false) AdminOrderService.ShipRequest request) {
        adminOrderService.ship(orderNo, request);
        return Result.ok();
    }

    @PutMapping("/{orderNo}/tracking")
    public Result<Void> updateTracking(@PathVariable String orderNo,
                                       @RequestBody(required = false) AdminOrderService.ShipRequest request) {
        adminOrderService.updateTracking(orderNo, request);
        return Result.ok();
    }

    @PostMapping("/{orderNo}/cancel")
    public Result<Void> cancel(@PathVariable String orderNo,
                               @RequestBody(required = false) AdminOrderService.ReasonRequest request) {
        adminOrderService.cancel(orderNo, request == null ? null : request.getReason());
        return Result.ok();
    }

    @PutMapping("/{orderNo}/remark")
    public Result<Void> updateRemark(@PathVariable String orderNo,
                                     @RequestBody(required = false) AdminOrderService.RemarkRequest request) {
        adminOrderService.updateRemark(orderNo, request == null ? null : request.getAdminRemark());
        return Result.ok();
    }
}
