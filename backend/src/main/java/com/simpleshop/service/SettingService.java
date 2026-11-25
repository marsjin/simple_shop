package com.simpleshop.service;

import com.simpleshop.entity.ShopSetting;

import java.util.Map;

public interface SettingService {

    Map<String, Object> publicSettings();

    ShopSetting adminSettings();

    ShopSetting update(ShopSetting form);
}
