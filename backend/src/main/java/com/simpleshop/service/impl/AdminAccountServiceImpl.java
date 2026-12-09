package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simpleshop.common.BizException;
import com.simpleshop.common.JwtUtil;
import com.simpleshop.common.PageResult;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.AdminRole;
import com.simpleshop.entity.Role;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.AdminRoleMapper;
import com.simpleshop.mapper.RoleMapper;
import com.simpleshop.service.AdminAccountService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminAccountServiceImpl implements AdminAccountService {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final AdminMapper adminMapper;

    private final AdminRoleMapper adminRoleMapper;

    private final RoleMapper roleMapper;

    private final PasswordEncoder passwordEncoder;

    public AdminAccountServiceImpl(AdminMapper adminMapper, AdminRoleMapper adminRoleMapper,
                                   RoleMapper roleMapper, PasswordEncoder passwordEncoder) {
        this.adminMapper = adminMapper;
        this.adminRoleMapper = adminRoleMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public PageResult<Map<String, Object>> list(String keyword, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = (size < 1 || size > 100) ? 20 : size;
        String kw = keyword == null ? "" : keyword.trim();

        Page<Admin> result = adminMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<Admin>()
                        .and(StringUtils.hasText(kw), w -> w.like(Admin::getUsername, kw)
                                .or().like(Admin::getName, kw))
                        .orderByAsc(Admin::getId));

        List<Long> adminIds = result.getRecords().stream().map(Admin::getId).toList();
        Map<Long, List<Role>> roleMap = rolesOf(adminIds);
        List<Map<String, Object>> list = result.getRecords().stream().map(admin -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", admin.getId());
            row.put("username", admin.getUsername());
            row.put("name", admin.getName());
            row.put("status", admin.getStatus());
            row.put("lastLoginAt", admin.getLastLoginAt());
            row.put("createdAt", admin.getCreatedAt());
            List<Role> roles = roleMap.getOrDefault(admin.getId(), List.of());
            row.put("roleIds", roles.stream().map(Role::getId).toList());
            row.put("roleNames", roles.stream().map(Role::getName).toList());
            return row;
        }).toList();
        return new PageResult<>(list, result.getTotal(), current, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(AdminForm form) {
        if (form == null || !StringUtils.hasText(form.getUsername())) {
            throw new BizException("请填写登录名");
        }
        if (!StringUtils.hasText(form.getPassword()) || form.getPassword().trim().length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        String username = form.getUsername().trim();
        Long exists = adminMapper.selectCount(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException("登录名已存在");
        }
        Admin admin = new Admin();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(form.getPassword().trim()));
        admin.setName(form.getName() == null ? "" : form.getName().trim());
        admin.setStatus(form.getStatus() == null ? 1 : checkStatus(form.getStatus()));
        LocalDateTime now = LocalDateTime.now();
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        adminMapper.insert(admin);
        assignRoles(admin.getId(), form.getRoleIds());
        return detail(admin.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long id, Long currentAdminId, AdminForm form) {
        Admin admin = adminMapper.selectById(id);
        if (admin == null) {
            throw new BizException("管理员不存在");
        }
        if (form == null) {
            throw new BizException("请填写管理员信息");
        }
        boolean superAdmin = isSuperAdmin(id);
        // 改密或禁用后需要立即让已签发的旧令牌失效
        boolean invalidateTokens = false;
        if (form.getName() != null) {
            admin.setName(form.getName().trim());
        }
        if (form.getStatus() != null) {
            int status = checkStatus(form.getStatus());
            if (superAdmin && status != 1) {
                throw new BizException("超级管理员不可禁用");
            }
            if (id.equals(currentAdminId) && status != 1) {
                throw new BizException("不能禁用当前登录账号");
            }
            admin.setStatus(status);
            if (status == 0) {
                invalidateTokens = true;
            }
        }
        if (StringUtils.hasText(form.getPassword())) {
            if (form.getPassword().trim().length() < 6) {
                throw new BizException("密码至少 6 位");
            }
            admin.setPassword(passwordEncoder.encode(form.getPassword().trim()));
            invalidateTokens = true;
        }
        if (invalidateTokens) {
            admin.setTokenVersion(JwtUtil.normalizeVersion(admin.getTokenVersion()) + 1);
        }
        admin.setUpdatedAt(LocalDateTime.now());
        adminMapper.updateById(admin);

        if (form.getRoleIds() != null) {
            if (superAdmin && !containsSuperRole(form.getRoleIds())) {
                throw new BizException("不能移除超级管理员的超管角色");
            }
            assignRoles(id, form.getRoleIds());
        }
        return detail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long currentAdminId) {
        if (id.equals(currentAdminId)) {
            throw new BizException("不能删除当前登录账号");
        }
        Admin admin = adminMapper.selectById(id);
        if (admin == null) {
            throw new BizException("管理员不存在");
        }
        if (isSuperAdmin(id)) {
            throw new BizException("超级管理员不可删除");
        }
        adminRoleMapper.delete(new LambdaQueryWrapper<AdminRole>().eq(AdminRole::getAdminId, id));
        adminMapper.deleteById(id);
    }

    private Map<String, Object> detail(Long id) {
        Admin admin = adminMapper.selectById(id);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", admin.getId());
        row.put("username", admin.getUsername());
        row.put("name", admin.getName());
        row.put("status", admin.getStatus());
        List<Role> roles = rolesOf(List.of(id)).getOrDefault(id, List.of());
        row.put("roleIds", roles.stream().map(Role::getId).toList());
        row.put("roleNames", roles.stream().map(Role::getName).toList());
        return row;
    }

    private void assignRoles(Long adminId, List<Long> roleIds) {
        adminRoleMapper.delete(new LambdaQueryWrapper<AdminRole>().eq(AdminRole::getAdminId, adminId));
        if (roleIds == null) {
            return;
        }
        for (Long roleId : roleIds.stream().filter(id -> id != null).distinct().toList()) {
            if (roleMapper.selectById(roleId) == null) {
                throw new BizException("角色不存在");
            }
            AdminRole relation = new AdminRole();
            relation.setAdminId(adminId);
            relation.setRoleId(roleId);
            adminRoleMapper.insert(relation);
        }
    }

    private Map<Long, List<Role>> rolesOf(List<Long> adminIds) {
        if (adminIds == null || adminIds.isEmpty()) {
            return Map.of();
        }
        List<AdminRole> relations = adminRoleMapper.selectList(new LambdaQueryWrapper<AdminRole>()
                .in(AdminRole::getAdminId, adminIds));
        List<Long> roleIds = relations.stream().map(AdminRole::getRoleId).distinct().toList();
        Map<Long, Role> roleMap = roleIds.isEmpty() ? Map.of()
                : roleMapper.selectBatchIds(roleIds).stream()
                .collect(Collectors.toMap(Role::getId, r -> r));
        Map<Long, List<Role>> result = new LinkedHashMap<>();
        for (AdminRole relation : relations) {
            Role role = roleMap.get(relation.getRoleId());
            if (role != null) {
                result.computeIfAbsent(relation.getAdminId(), k -> new ArrayList<>()).add(role);
            }
        }
        return result;
    }

    private boolean isSuperAdmin(Long adminId) {
        return rolesOf(List.of(adminId)).getOrDefault(adminId, List.of()).stream()
                .anyMatch(r -> SUPER_ADMIN_CODE.equals(r.getCode()));
    }

    private boolean containsSuperRole(List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return false;
        }
        return roleMapper.selectBatchIds(roleIds).stream()
                .anyMatch(r -> SUPER_ADMIN_CODE.equals(r.getCode()));
    }

    private int checkStatus(Integer status) {
        if (status != 0 && status != 1) {
            throw new BizException("管理员状态不正确");
        }
        return status;
    }
}
