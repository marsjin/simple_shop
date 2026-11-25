package com.simpleshop.controller;

import com.simpleshop.common.Result;
import com.simpleshop.service.SettingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingController {

    private final SettingService settingService;

    public SettingController(SettingService settingService) {
        this.settingService = settingService;
    }

    @GetMapping("/public")
    public Result<Map<String, Object>> publicSettings() {
        return Result.ok(settingService.publicSettings());
    }
}
