package com.simpleshop.service;

import lombok.Data;

import java.util.List;
import java.util.Map;

public interface RoleService {

    List<Map<String, Object>> list();

    Map<String, Object> create(RoleForm form);

    Map<String, Object> update(Long id, RoleForm form);

    void delete(Long id);

    void assignMenus(Long id, List<Long> menuIds);

    @Data
    class RoleForm {
        private String name;
        private String code;
        private Integer status;
        private String remark;
        private List<Long> menuIds;
    }
}
