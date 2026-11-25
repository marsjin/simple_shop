package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.AdminRole;
import com.simpleshop.entity.Menu;
import com.simpleshop.entity.Role;
import com.simpleshop.entity.RoleMenu;
import com.simpleshop.mapper.AdminRoleMapper;
import com.simpleshop.mapper.MenuMapper;
import com.simpleshop.mapper.RoleMapper;
import com.simpleshop.mapper.RoleMenuMapper;
import com.simpleshop.service.RoleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RoleServiceImpl implements RoleService {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final RoleMapper roleMapper;

    private final RoleMenuMapper roleMenuMapper;

    private final AdminRoleMapper adminRoleMapper;

    private final MenuMapper menuMapper;

    public RoleServiceImpl(RoleMapper roleMapper, RoleMenuMapper roleMenuMapper,
                           AdminRoleMapper adminRoleMapper, MenuMapper menuMapper) {
        this.roleMapper = roleMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.adminRoleMapper = adminRoleMapper;
        this.menuMapper = menuMapper;
    }

    @Override
    public List<Map<String, Object>> list() {
        List<Role> roles = roleMapper.selectList(new LambdaQueryWrapper<Role>()
                .orderByAsc(Role::getId));
        List<Long> roleIds = roles.stream().map(Role::getId).toList();
        Map<Long, List<Long>> menuMap = roleIds.isEmpty() ? Map.of()
                : roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenu>()
                        .in(RoleMenu::getRoleId, roleIds))
                .stream()
                .collect(Collectors.groupingBy(RoleMenu::getRoleId,
                        Collectors.mapping(RoleMenu::getMenuId, Collectors.toList())));
        return roles.stream().map(role -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", role.getId());
            row.put("name", role.getName());
            row.put("code", role.getCode());
            row.put("status", role.getStatus());
            row.put("remark", role.getRemark());
            row.put("createdAt", role.getCreatedAt());
            row.put("menuIds", menuMap.getOrDefault(role.getId(), List.of()));
            return row;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(RoleForm form) {
        if (form == null || !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写角色名称");
        }
        if (!StringUtils.hasText(form.getCode())) {
            throw new BizException("请填写角色编码");
        }
        String code = form.getCode().trim().toUpperCase();
        if (SUPER_ADMIN_CODE.equals(code)) {
            throw new BizException("内置超管角色编码不可使用");
        }
        Long exists = roleMapper.selectCount(new LambdaQueryWrapper<Role>().eq(Role::getCode, code));
        if (exists != null && exists > 0) {
            throw new BizException("角色编码已存在");
        }
        Role role = new Role();
        role.setName(form.getName().trim());
        role.setCode(code);
        role.setStatus(form.getStatus() == null ? 1 : checkStatus(form.getStatus()));
        role.setRemark(form.getRemark() == null ? "" : form.getRemark().trim());
        LocalDateTime now = LocalDateTime.now();
        role.setCreatedAt(now);
        role.setUpdatedAt(now);
        roleMapper.insert(role);
        if (form.getMenuIds() != null) {
            assignMenus(role.getId(), form.getMenuIds());
        }
        return detail(role.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long id, RoleForm form) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw new BizException("角色不存在");
        }
        if (form == null) {
            throw new BizException("请填写角色信息");
        }
        boolean superAdmin = SUPER_ADMIN_CODE.equals(role.getCode());
        if (form.getName() != null) {
            if (!StringUtils.hasText(form.getName())) {
                throw new BizException("请填写角色名称");
            }
            role.setName(form.getName().trim());
        }
        if (form.getCode() != null && !form.getCode().trim().equalsIgnoreCase(role.getCode())) {
            if (superAdmin) {
                throw new BizException("内置超管角色编码不可修改");
            }
            String code = form.getCode().trim().toUpperCase();
            if (SUPER_ADMIN_CODE.equals(code)) {
                throw new BizException("内置超管角色编码不可使用");
            }
            Long exists = roleMapper.selectCount(new LambdaQueryWrapper<Role>()
                    .eq(Role::getCode, code)
                    .ne(Role::getId, id));
            if (exists != null && exists > 0) {
                throw new BizException("角色编码已存在");
            }
            role.setCode(code);
        }
        if (form.getStatus() != null) {
            int status = checkStatus(form.getStatus());
            if (superAdmin && status != 1) {
                throw new BizException("内置超管角色不可禁用");
            }
            role.setStatus(status);
        }
        if (form.getRemark() != null) {
            role.setRemark(form.getRemark().trim());
        }
        role.setUpdatedAt(LocalDateTime.now());
        roleMapper.updateById(role);
        if (form.getMenuIds() != null) {
            assignMenus(id, form.getMenuIds());
        }
        return detail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw new BizException("角色不存在");
        }
        if (SUPER_ADMIN_CODE.equals(role.getCode())) {
            throw new BizException("内置超管角色不可删除");
        }
        Long adminCount = adminRoleMapper.selectCount(new LambdaQueryWrapper<AdminRole>()
                .eq(AdminRole::getRoleId, id));
        if (adminCount != null && adminCount > 0) {
            throw new BizException("该角色仍被管理员使用，不能删除");
        }
        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getRoleId, id));
        roleMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long id, List<Long> menuIds) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw new BizException("角色不存在");
        }
        roleMenuMapper.delete(new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getRoleId, id));
        if (menuIds == null || menuIds.isEmpty()) {
            return;
        }
        for (Long menuId : menuIds.stream().filter(mid -> mid != null).distinct().toList()) {
            if (menuMapper.selectById(menuId) == null) {
                continue;
            }
            RoleMenu relation = new RoleMenu();
            relation.setRoleId(id);
            relation.setMenuId(menuId);
            roleMenuMapper.insert(relation);
        }
    }

    private Map<String, Object> detail(Long id) {
        Role role = roleMapper.selectById(id);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", role.getId());
        row.put("name", role.getName());
        row.put("code", role.getCode());
        row.put("status", role.getStatus());
        row.put("remark", role.getRemark());
        row.put("menuIds", roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenu>()
                        .eq(RoleMenu::getRoleId, id))
                .stream().map(RoleMenu::getMenuId).toList());
        return row;
    }

    private int checkStatus(Integer status) {
        if (status != 0 && status != 1) {
            throw new BizException("角色状态不正确");
        }
        return status;
    }
}
