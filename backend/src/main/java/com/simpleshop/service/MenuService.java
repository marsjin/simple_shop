package com.simpleshop.service;

import lombok.Data;

import java.util.List;
import java.util.Map;

public interface MenuService {

    /** 全部菜单（含停用），树形结构 */
    List<Map<String, Object>> tree();

    Map<String, Object> create(MenuForm form);

    Map<String, Object> update(Long id, MenuForm form);

    void delete(Long id);

    @Data
    class MenuForm {
        private Long parentId;
        private String name;
        private String type;
        private String path;
        private String component;
        private String permission;
        private String icon;
        private Integer sort;
        private Integer status;
    }
}
