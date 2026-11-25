package com.simpleshop.controller.admin;

import com.simpleshop.common.Result;
import com.simpleshop.entity.ShopSetting;
import com.simpleshop.service.SettingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/settings")
public class AdminSettingController {

    private final SettingService settingService;

    public AdminSettingController(SettingService settingService) {
        this.settingService = settingService;
    }

    @GetMapping
    public Result<ShopSetting> get() {
        return Result.ok(settingService.adminSettings());
    }

    @PutMapping
    public Result<ShopSetting> update(@RequestBody ShopSetting form) {
        return Result.ok(settingService.update(form));
    }
}
