package com.simpleshop.controller.admin;

import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.service.AdminUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String phone,
                                                        @RequestParam(required = false) String startTime,
                                                        @RequestParam(required = false) String endTime,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        String kw = (phone != null && !phone.isBlank()) ? phone : keyword;
        return Result.ok(adminUserService.list(kw, startTime, endTime, page, size));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(adminUserService.detail(id));
    }

    /**
     * 编辑用户：支持 nickname 和 status 字段，null 表示不修改
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String nickname = body.get("nickname") == null
                ? null : String.valueOf(body.get("nickname"));
        Integer status = null;
        Object statusObj = body.get("status");
        if (statusObj != null) {
            status = ((Number) statusObj).intValue();
        }
        adminUserService.update(id, nickname, status);
        return Result.ok();
    }
}
