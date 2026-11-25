package com.simpleshop.service;

import com.simpleshop.entity.Menu;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface PermissionService {

    boolean isSuperAdmin(Long adminId);

    Set<String> permissions(Long adminId);

    List<Map<String, Object>> menuTree(Long adminId);

    List<Menu> allMenus();
}
