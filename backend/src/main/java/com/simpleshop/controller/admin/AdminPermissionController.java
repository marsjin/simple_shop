package com.simpleshop.controller.admin;

import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.entity.Menu;
import com.simpleshop.service.PermissionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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

    @GetMapping("/menus")
    public Result<List<Map<String, Object>>> menus() {
        List<Menu> all = permissionService.allMenus();
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        for (Menu menu : all) {
            nodes.put(menu.getId(), toNode(menu));
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Menu menu : all) {
            Map<String, Object> node = nodes.get(menu.getId());
            Map<String, Object> parent = nodes.get(menu.getParentId());
            if (menu.getParentId() == null || menu.getParentId() == 0 || parent == null) {
                roots.add(node);
            } else {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children =
                        (List<Map<String, Object>>) parent.computeIfAbsent("children", k -> new ArrayList<>());
                children.add(node);
            }
        }
        return Result.ok(roots);
    }

    private Map<String, Object> toNode(Menu menu) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", menu.getId());
        node.put("parentId", menu.getParentId());
        node.put("name", menu.getName());
        node.put("type", menu.getType());
        node.put("path", menu.getPath());
        node.put("permission", menu.getPermission());
        node.put("sort", menu.getSort());
        return node;
    }
}
