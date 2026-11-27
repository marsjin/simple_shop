package com.simpleshop.service.impl;

import com.simpleshop.common.BizException;
import com.simpleshop.entity.ShopSetting;
import com.simpleshop.mapper.ShopSettingMapper;
import com.simpleshop.service.SettingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SettingServiceImpl implements SettingService {

    private static final int SETTING_ID = 1;

    private final ShopSettingMapper settingMapper;

    public SettingServiceImpl(ShopSettingMapper settingMapper) {
        this.settingMapper = settingMapper;
    }

    @Override
    public Map<String, Object> publicSettings() {
        ShopSetting setting = ensureSetting();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shopName", setting.getShopName());
        data.put("freightType", setting.getFreightType());
        data.put("freightFixed", setting.getFreightFixed());
        data.put("freightFreeThreshold", setting.getFreightFreeThreshold());
        data.put("wechatQr", setting.getWechatQr());
        data.put("alipayQr", setting.getAlipayQr());
        data.put("payAccountText", setting.getPayAccountText());
        data.put("serviceContact", setting.getServiceContact());
        data.put("payTimeoutMinutes", setting.getPayTimeoutMinutes());
        data.put("autoCompleteDays", setting.getAutoCompleteDays());
        return data;
    }

    @Override
    public ShopSetting adminSettings() {
        return ensureSetting();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShopSetting update(ShopSetting form) {
        if (form == null) {
            throw new BizException("请填写店铺设置");
        }
        ShopSetting setting = ensureSetting();
        if (StringUtils.hasText(form.getShopName())) {
            setting.setShopName(form.getShopName().trim());
        }
        if (form.getFreightType() != null) {
            if (form.getFreightType() < 0 || form.getFreightType() > 2) {
                throw new BizException("运费规则不正确");
            }
            setting.setFreightType(form.getFreightType());
        }
        if (form.getFreightFixed() != null) {
            if (form.getFreightFixed().compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException("固定运费不能为负数");
            }
            setting.setFreightFixed(form.getFreightFixed().setScale(2, RoundingMode.HALF_UP));
        }
        if (form.getFreightFreeThreshold() != null) {
            if (form.getFreightFreeThreshold().compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException("包邮门槛不能为负数");
            }
            setting.setFreightFreeThreshold(form.getFreightFreeThreshold().setScale(2, RoundingMode.HALF_UP));
        }
        if (form.getWechatQr() != null) {
            setting.setWechatQr(form.getWechatQr().trim());
        }
        if (form.getAlipayQr() != null) {
            setting.setAlipayQr(form.getAlipayQr().trim());
        }
        if (form.getPayAccountText() != null) {
            setting.setPayAccountText(form.getPayAccountText().trim());
        }
        if (form.getServiceContact() != null) {
            setting.setServiceContact(form.getServiceContact().trim());
        }
        if (form.getPayTimeoutMinutes() != null) {
            if (form.getPayTimeoutMinutes() <= 0) {
                throw new BizException("支付超时时间必须大于 0 分钟");
            }
            setting.setPayTimeoutMinutes(form.getPayTimeoutMinutes());
        }
        if (form.getAutoCompleteDays() != null) {
            if (form.getAutoCompleteDays() <= 0) {
                throw new BizException("自动确认收货天数必须大于 0");
            }
            setting.setAutoCompleteDays(form.getAutoCompleteDays());
        }
        setting.setUpdatedAt(LocalDateTime.now());
        settingMapper.updateById(setting);
        return settingMapper.selectById(SETTING_ID);
    }

    private ShopSetting ensureSetting() {
        ShopSetting setting = settingMapper.selectById(SETTING_ID);
        if (setting != null) {
            return setting;
        }
        setting = new ShopSetting();
        setting.setId(SETTING_ID);
        setting.setShopName("极简商城");
        setting.setFreightType(0);
        setting.setFreightFixed(BigDecimal.ZERO.setScale(2));
        setting.setFreightFreeThreshold(BigDecimal.ZERO.setScale(2));
        setting.setWechatQr("");
        setting.setAlipayQr("");
        setting.setPayAccountText("");
        setting.setServiceContact("");
        setting.setPayTimeoutMinutes(30);
        setting.setAutoCompleteDays(10);
        setting.setUpdatedAt(LocalDateTime.now());
        settingMapper.insert(setting);
        return setting;
    }
}
