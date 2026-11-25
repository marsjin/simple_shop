package com.simpleshop.controller.admin;

import com.simpleshop.common.BizException;
import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.service.InventoryService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminInventoryController {

    private final InventoryService inventoryService;

    public AdminInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/inventories")
    public Result<PageResult<Map<String, Object>>> ledger(@RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Boolean lowStock,
                                                         @RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "20") long size) {
        return Result.ok(inventoryService.ledger(keyword, lowStock, page, size));
    }

    @PutMapping("/inventories/{skuId}/adjust")
    public Result<Void> adjust(@PathVariable Long skuId, @RequestBody AdjustRequest request) {
        if (request == null || request.getChangeQty() == null || request.getChangeQty() == 0) {
            throw new BizException("请填写变动数量");
        }
        if (request.getType() == null) {
            throw new BizException("请选择变动类型");
        }
        if (!StringUtils.hasText(request.getRemark())) {
            throw new BizException("请填写调整原因");
        }
        inventoryService.adjust(skuId, request.getChangeQty(), request.getType(),
                request.getRemark().trim(), "ADMIN#" + UserContext.userId());
        return Result.ok();
    }

    @GetMapping("/inventory-logs")
    public Result<PageResult<Map<String, Object>>> logs(@RequestParam(required = false) Long skuId,
                                                        @RequestParam(required = false) Integer type,
                                                        @RequestParam(required = false) String startTime,
                                                        @RequestParam(required = false) String endTime,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        return Result.ok(inventoryService.logs(skuId, type, startTime, endTime, page, size));
    }

    @lombok.Data
    public static class AdjustRequest {
        private Integer changeQty;
        private Integer type;
        private String remark;
    }
}
