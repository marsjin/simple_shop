package com.simpleshop;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.AdminRole;
import com.simpleshop.entity.Role;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.AdminRoleMapper;
import com.simpleshop.mapper.RoleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 启动时保证"最小可用管理员体系"存在：仅超级管理员 admin 账号。
 *
 * 设计原则（RBAC 三层分层）：
 *  - 角色定义 + 角色-菜单分配：由 sql/schema.sql 维护（单一事实来源，全新安装生效）
 *  - 账号 + 账号-角色绑定：仅保留系统必需的超级管理员种子账号，其余账号由超管在后台「账号管理」手动创建
 *
 * 注意：本类不再硬编码创建 SHOP_MANAGER 角色或 shop 分享账号。
 * 分享账号请由超管登录后台 → 账号管理 → 新增管理员，手动指定登录名/密码并分配 SHOP_MANAGER 角色。
 * 现有数据库若缺少 SHOP_MANAGER 角色，请执行 sql/migrations 下的迁移脚本补齐。
 */
@Component
public class AdminDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminDataInitializer.class);

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final AdminMapper adminMapper;
    private final AdminRoleMapper adminRoleMapper;
    private final RoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminDataInitializer(AdminMapper adminMapper, AdminRoleMapper adminRoleMapper,
                                RoleMapper roleMapper, PasswordEncoder passwordEncoder) {
        this.adminMapper = adminMapper;
        this.adminRoleMapper = adminRoleMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSuperAdminAccount();
    }

    private void ensureSuperAdminAccount() {
        Admin admin = adminMapper.selectOne(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getUsername, "admin"));
        if (admin == null) {
            admin = new Admin();
            admin.setUsername("admin");
            admin.setPassword(passwordEncoder.encode("admin123"));
            admin.setName("超级管理员");
            admin.setStatus(1);
            adminMapper.insert(admin);
            log.info("已自动创建管理员账号：admin / admin123（超级管理员）");
        }
        bindRoleIfMissing(admin.getId(), SUPER_ADMIN_CODE);
    }

    private void bindRoleIfMissing(Long adminId, String roleCode) {
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getCode, roleCode));
        if (role == null) {
            log.warn("角色 {} 不存在，跳过为 admin(id={}) 绑定。请检查 sql/schema.sql 是否已初始化该角色", roleCode, adminId);
            return;
        }
        AdminRole existing = adminRoleMapper.selectOne(new LambdaQueryWrapper<AdminRole>()
                .eq(AdminRole::getAdminId, adminId)
                .eq(AdminRole::getRoleId, role.getId()));
        if (existing == null) {
            AdminRole relation = new AdminRole();
            relation.setAdminId(adminId);
            relation.setRoleId(role.getId());
            adminRoleMapper.insert(relation);
        }
    }
}
