package com.simpleshop.controller.admin;

import com.simpleshop.common.PageResult;
import com.simpleshop.common.Result;
import com.simpleshop.entity.AccessLog;
import com.simpleshop.service.AccessLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/access-logs")
public class AdminAccessLogController {

    private final AccessLogService accessLogService;

    public AdminAccessLogController(AccessLogService accessLogService) {
        this.accessLogService = accessLogService;
    }

    @GetMapping
    public Result<PageResult<AccessLog>> list(@RequestParam(defaultValue = "1") long page,
                                             @RequestParam(defaultValue = "20") long size,
                                             @RequestParam(required = false) String source,
                                             @RequestParam(required = false) String logType,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate) {
        return Result.ok(accessLogService.page(page, size, source, logType, keyword, startDate, endDate));
    }
}
