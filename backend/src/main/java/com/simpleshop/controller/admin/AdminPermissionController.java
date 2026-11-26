package com.simpleshop.controller.admin;

import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.service.PermissionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminPermissionController {

    private final PermissionService permissionService;

    public AdminPermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @GetMapping("/me/menus")
    public Result<List<Map<String, Object>>> myMenus() {
        return Result.ok(permissionService.menuTree(UserContext.userId()));
    }
}
