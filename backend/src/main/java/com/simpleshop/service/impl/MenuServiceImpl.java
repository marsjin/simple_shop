package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.Menu;
import com.simpleshop.entity.RoleMenu;
import com.simpleshop.mapper.MenuMapper;
import com.simpleshop.mapper.RoleMenuMapper;
import com.simpleshop.service.MenuService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class MenuServiceImpl implements MenuService {

    private final MenuMapper menuMapper;

    private final RoleMenuMapper roleMenuMapper;

    public MenuServiceImpl(MenuMapper menuMapper, RoleMenuMapper roleMenuMapper) {
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
    }

    @Override
    public List<Map<String, Object>> tree() {
        List<Menu> all = menuMapper.selectList(new LambdaQueryWrapper<Menu>()
                .orderByAsc(Menu::getSort)
                .orderByAsc(Menu::getId));
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        for (Menu menu : all) {
            nodes.put(menu.getId(), toNode(menu));
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Menu menu : all) {
            Map<String, Object> node = nodes.get(menu.getId());
            Map<String, Object> parent = menu.getParentId() == null ? null : nodes.get(menu.getParentId());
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
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(MenuForm form) {
        validate(form);
        Menu menu = new Menu();
        apply(menu, form);
        LocalDateTime now = LocalDateTime.now();
        menu.setCreatedAt(now);
        menu.setUpdatedAt(now);
        menuMapper.insert(menu);
        return toNode(menuMapper.selectById(menu.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long id, MenuForm form) {
        Menu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw new BizException("菜单不存在");
        }
        validate(form);
        Long parentId = form.getParentId() == null ? 0L : form.getParentId();
        if (parentId.equals(id)) {
            throw new BizException("上级菜单不能是自身");
        }
        ensureNoCycle(id, parentId);
        apply(menu, form);
        menu.setUpdatedAt(LocalDateTime.now());
        menuMapper.updateById(menu);
        return toNode(menuMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Menu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw new BizException("菜单不存在");
        }
        Long children = menuMapper.selectCount(new LambdaQueryWrapper<Menu>().eq(Menu::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException("该菜单下还有子菜单，请先删除子菜单");
        }
        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getMenuId, id));
        menuMapper.deleteById(id);
    }

    private void ensureNoCycle(Long id, Long parentId) {
        Long cursor = parentId;
        int guard = 0;
        while (cursor != null && cursor > 0 && guard++ < 50) {
            if (cursor.equals(id)) {
                throw new BizException("不能将菜单移动到自己的下级");
            }
            Menu parent = menuMapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
    }

    private void validate(MenuForm form) {
        if (form == null || !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写菜单名称");
        }
        String type = StringUtils.hasText(form.getType()) ? form.getType().trim() : "MENU";
        if (!"MENU".equals(type) && !"BUTTON".equals(type)) {
            throw new BizException("菜单类型只能是 MENU 或 BUTTON");
        }
        if ("MENU".equals(type) && !StringUtils.hasText(form.getPath())) {
            throw new BizException("请填写菜单路径");
        }
        if (form.getStatus() != null && form.getStatus() != 0 && form.getStatus() != 1) {
            throw new BizException("菜单状态不正确");
        }
    }

    private void apply(Menu menu, MenuForm form) {
        menu.setParentId(form.getParentId() == null ? 0L : form.getParentId());
        menu.setName(form.getName().trim());
        menu.setType(StringUtils.hasText(form.getType()) ? form.getType().trim() : "MENU");
        menu.setPath(form.getPath() == null ? "" : form.getPath().trim());
        menu.setComponent(form.getComponent() == null ? "" : form.getComponent().trim());
        menu.setPermission(form.getPermission() == null ? "" : form.getPermission().trim());
        menu.setIcon(form.getIcon() == null ? "" : form.getIcon().trim());
        menu.setSort(form.getSort() == null ? 0 : form.getSort());
        menu.setStatus(form.getStatus() == null ? 1 : form.getStatus());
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
        node.put("status", menu.getStatus());
        return node;
    }
}
