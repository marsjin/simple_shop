package com.simpleshop.service;

import com.simpleshop.common.PageResult;
import lombok.Data;

import java.util.List;
import java.util.Map;

public interface AdminAccountService {

    PageResult<Map<String, Object>> list(String keyword, long page, long size);

    Map<String, Object> create(AdminForm form);

    Map<String, Object> update(Long id, Long currentAdminId, AdminForm form);

    void delete(Long id, Long currentAdminId);

    @Data
    class AdminForm {
        private String username;
        private String password;
        private String name;
        private Integer status;
        private List<Long> roleIds;
    }
}
