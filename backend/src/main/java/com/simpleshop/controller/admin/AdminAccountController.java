package com.simpleshop.controller.admin;

import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.service.AdminAccountService;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/admin/admins")
public class AdminAccountController {

    private final AdminAccountService adminAccountService;

    public AdminAccountController(AdminAccountService adminAccountService) {
        this.adminAccountService = adminAccountService;
    }

    @GetMapping
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        return Result.ok(adminAccountService.list(keyword, page, size));
    }

    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody AdminAccountService.AdminForm form) {
        return Result.ok(adminAccountService.create(form));
    }

    @PutMapping("/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id,
                                              @RequestBody AdminAccountService.AdminForm form) {
        return Result.ok(adminAccountService.update(id, UserContext.userId(), form));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminAccountService.delete(id, UserContext.userId());
        return Result.ok();
    }
}
