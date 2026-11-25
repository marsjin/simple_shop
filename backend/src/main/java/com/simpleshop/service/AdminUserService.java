package com.simpleshop.service;

import com.simpleshop.common.PageResult;

import java.util.Map;

public interface AdminUserService {

    PageResult<Map<String, Object>> list(String keyword, String startTime, String endTime, long page, long size);

    Map<String, Object> detail(Long id);
}
