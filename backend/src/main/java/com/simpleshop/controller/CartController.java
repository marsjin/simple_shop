package com.simpleshop.controller;

import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.service.CartService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public Result<Map<String, Object>> list() {
        return Result.ok(cartService.list(UserContext.userId()));
    }

    @PostMapping
    public Result<Map<String, Object>> add(@RequestBody AddRequest request) {
        return Result.ok(cartService.add(UserContext.userId(), request.getSkuId(),
                request.getQuantity() == null ? 1 : request.getQuantity()));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody UpdateRequest request) {
        cartService.update(UserContext.userId(), id, request.getQuantity(), request.getChecked());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> remove(@PathVariable Long id) {
        cartService.remove(UserContext.userId(), id);
        return Result.ok();
    }

    @DeleteMapping
    public Result<Void> clear() {
        cartService.clear(UserContext.userId());
        return Result.ok();
    }

    @lombok.Data
    public static class AddRequest {
        private Long skuId;
        private Integer quantity;
    }

    @lombok.Data
    public static class UpdateRequest {
        private Integer quantity;
        private Boolean checked;
    }
}
