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

@Component
public class AdminDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminDataInitializer.class);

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
        Long count = adminMapper.selectCount(new LambdaQueryWrapper<>());
        if (count != null && count > 0) {
            return;
        }
        Admin admin = new Admin();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setName("店长");
        admin.setStatus(1);
        adminMapper.insert(admin);
        Role superRole = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getCode, "SUPER_ADMIN"));
        if (superRole != null) {
            AdminRole relation = new AdminRole();
            relation.setAdminId(admin.getId());
            relation.setRoleId(superRole.getId());
            adminRoleMapper.insert(relation);
        }
        log.info("已初始化默认管理员账号：admin / admin123，请登录后尽快修改密码");
    }
}
