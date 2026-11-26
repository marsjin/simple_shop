package com.simpleshop;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.entity.Admin;
import com.simpleshop.entity.AdminRole;
import com.simpleshop.entity.Role;
import com.simpleshop.entity.RoleMenu;
import com.simpleshop.mapper.AdminMapper;
import com.simpleshop.mapper.AdminRoleMapper;
import com.simpleshop.mapper.RoleMapper;
import com.simpleshop.mapper.RoleMenuMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 启动时保证"最小可用管理员体系"存在。
 * 所有操作均为幂等：已存在则跳过，不存在则补齐。
 *
 * 自动补齐：
 *  - 店长角色（SHOP_MANAGER，菜单 1-7，比超管少 账号/角色/菜单 管理）
 *  - 超级管理员 admin / admin123 + 绑定 SUPER_ADMIN 角色
 *  - 演示账号 admin2 / admin123 + 绑定 SHOP_MANAGER 角色（对外分享用）
 */
@Component
public class AdminDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminDataInitializer.class);

    private static final String SHOP_MANAGER_CODE = "SHOP_MANAGER";

    /** 店长可访问的菜单 id（对应 schema.sql menus seed 的 1-7 号）。 */
    private static final List<Integer> SHOP_MANAGER_MENU_IDS =
            List.of(1, 2, 3, 4, 5, 6, 7);

    private final AdminMapper adminMapper;
    private final AdminRoleMapper adminRoleMapper;
    private final RoleMapper roleMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminDataInitializer(AdminMapper adminMapper, AdminRoleMapper adminRoleMapper,
                                RoleMapper roleMapper, RoleMenuMapper roleMenuMapper,
                                PasswordEncoder passwordEncoder) {
        this.adminMapper = adminMapper;
        this.adminRoleMapper = adminRoleMapper;
        this.roleMapper = roleMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureShopManagerRole();
        ensureSuperAdminAccount();
        ensureShopManagerAccount();
    }

    private void ensureShopManagerRole() {
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getCode, SHOP_MANAGER_CODE));
        if (role == null) {
            role = new Role();
            role.setName("店长");
            role.setCode(SHOP_MANAGER_CODE);
            role.setStatus(1);
            role.setRemark("运营级角色，可管理商品/订单/用户/库存等，不可管理账号/角色/菜单");
            roleMapper.insert(role);
            log.info("已自动创建角色：店长（SHOP_MANAGER）");
        }

        // 为店长补齐 role_menus（缺失的补上）
        List<RoleMenu> existing = roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenu>()
                .eq(RoleMenu::getRoleId, role.getId()));
        for (Integer menuId : SHOP_MANAGER_MENU_IDS) {
            boolean has = existing.stream().anyMatch(rm -> rm.getMenuId().equals(menuId.longValue()));
            if (!has) {
                RoleMenu rm = new RoleMenu();
                rm.setRoleId(role.getId());
                rm.setMenuId(menuId.longValue());
                roleMenuMapper.insert(rm);
            }
        }
    }

    private void ensureSuperAdminAccount() {
        Admin admin = adminMapper.selectOne(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getUsername, "admin"));
        if (admin == null) {
            admin = new Admin();
            admin.setUsername("admin");
            admin.setPassword(passwordEncoder.encode("admin123"));
            admin.setName("店长");
            admin.setStatus(1);
            adminMapper.insert(admin);
            log.info("已自动创建管理员账号：admin / admin123（超级管理员）");
        }
        bindRoleIfMissing(admin.getId(), "SUPER_ADMIN");
    }

    private void ensureShopManagerAccount() {
        Admin admin2 = adminMapper.selectOne(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getUsername, "admin2"));
        if (admin2 == null) {
            admin2 = new Admin();
            admin2.setUsername("admin2");
            admin2.setPassword(passwordEncoder.encode("admin123"));
            admin2.setName("店长（演示）");
            admin2.setStatus(1);
            adminMapper.insert(admin2);
            log.info("已自动创建演示账号：admin2 / admin123（店长角色，适合对外分享）");
        }
        bindRoleIfMissing(admin2.getId(), SHOP_MANAGER_CODE);
    }

    private void bindRoleIfMissing(Long adminId, String roleCode) {
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getCode, roleCode));
        if (role == null) {
            log.warn("角色 {} 不存在，跳过为 admin(id={}) 绑定", roleCode, adminId);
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
