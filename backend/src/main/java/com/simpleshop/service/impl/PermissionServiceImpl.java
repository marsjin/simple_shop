package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.entity.AdminRole;
import com.simpleshop.entity.Menu;
import com.simpleshop.entity.Role;
import com.simpleshop.entity.RoleMenu;
import com.simpleshop.mapper.AdminRoleMapper;
import com.simpleshop.mapper.MenuMapper;
import com.simpleshop.mapper.RoleMapper;
import com.simpleshop.mapper.RoleMenuMapper;
import com.simpleshop.service.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PermissionServiceImpl implements PermissionService {

    public static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final AdminRoleMapper adminRoleMapper;

    private final RoleMapper roleMapper;

    private final RoleMenuMapper roleMenuMapper;

    private final MenuMapper menuMapper;

    public PermissionServiceImpl(AdminRoleMapper adminRoleMapper, RoleMapper roleMapper,
                                 RoleMenuMapper roleMenuMapper, MenuMapper menuMapper) {
        this.adminRoleMapper = adminRoleMapper;
        this.roleMapper = roleMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.menuMapper = menuMapper;
    }

    @Override
    public boolean isSuperAdmin(Long adminId) {
        return rolesOf(adminId).stream().anyMatch(r -> SUPER_ADMIN_CODE.equals(r.getCode()));
    }

    @Override
    public Set<String> permissions(Long adminId) {
        List<Menu> menus = menusOf(adminId);
        return menus.stream()
                .map(Menu::getPermission)
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public List<Map<String, Object>> menuTree(Long adminId) {
        List<Menu> menus = menusOf(adminId).stream()
                .filter(m -> !"BUTTON".equals(m.getType()))
                .sorted(Comparator.comparing(m -> m.getSort() == null ? 0 : m.getSort()))
                .toList();
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        for (Menu menu : menus) {
            nodes.put(menu.getId(), toNode(menu));
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Menu menu : menus) {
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
        return roots;
    }

    @Override
    public List<Menu> allMenus() {
        return menuMapper.selectList(new LambdaQueryWrapper<Menu>()
                .eq(Menu::getStatus, 1)
                .orderByAsc(Menu::getSort)
                .orderByAsc(Menu::getId));
    }

    private List<Role> rolesOf(Long adminId) {
        List<Long> roleIds = adminRoleMapper.selectList(new LambdaQueryWrapper<AdminRole>()
                        .eq(AdminRole::getAdminId, adminId))
                .stream().map(AdminRole::getRoleId).toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectBatchIds(roleIds).stream()
                .filter(r -> r.getStatus() != null && r.getStatus() == 1)
                .toList();
    }

    private List<Menu> menusOf(Long adminId) {
        List<Role> roles = rolesOf(adminId);
        if (roles.stream().anyMatch(r -> SUPER_ADMIN_CODE.equals(r.getCode()))) {
            return allMenus();
        }
        List<Long> roleIds = roles.stream().map(Role::getId).toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenu>()
                        .in(RoleMenu::getRoleId, roleIds))
                .stream().map(RoleMenu::getMenuId).distinct().toList();
        if (menuIds.isEmpty()) {
            return List.of();
        }
        return menuMapper.selectBatchIds(menuIds).stream()
                .filter(m -> m.getStatus() != null && m.getStatus() == 1)
                .toList();
    }

    private Map<String, Object> toNode(Menu menu) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", menu.getId());
        node.put("parentId", menu.getParentId());
        node.put("name", menu.getName());
        node.put("type", menu.getType());
        node.put("path", menu.getPath());
        node.put("component", menu.getComponent());
        node.put("permission", menu.getPermission());
        node.put("icon", menu.getIcon());
        node.put("sort", menu.getSort());
        return node;
    }
}
