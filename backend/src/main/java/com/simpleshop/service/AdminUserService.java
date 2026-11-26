package com.simpleshop.service;

import com.simpleshop.common.PageResult;

import java.util.Map;

public interface AdminUserService {

    PageResult<Map<String, Object>> list(String keyword, String startTime, String endTime, long page, long size);

    Map<String, Object> detail(Long id);

    /**
     * 更新用户昵称或状态（允许单独传任意一个，null 表示不更新）
     */
    void update(Long id, String nickname, Integer status);
}
