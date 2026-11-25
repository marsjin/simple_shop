package com.simpleshop.controller;

import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.service.ProductQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class ProductController {

    private final ProductQueryService productQueryService;

    public ProductController(ProductQueryService productQueryService) {
        this.productQueryService = productQueryService;
    }

    @GetMapping("/api/products")
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) Long categoryId,
                                                       @RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "10") long size) {
        return Result.ok(productQueryService.list(categoryId, page, size));
    }

    @GetMapping("/api/products/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(productQueryService.detail(id));
    }

    @GetMapping("/api/categories")
    public Result<List<Map<String, Object>>> categories() {
        return Result.ok(productQueryService.listCategories());
    }
}
