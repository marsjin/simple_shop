package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.mapper.UserAddressMapper;
import com.simpleshop.service.AddressService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AddressServiceImpl implements AddressService {

    private static final int MAX_ADDRESS = 20;

    private final UserAddressMapper addressMapper;

    public AddressServiceImpl(UserAddressMapper addressMapper) {
        this.addressMapper = addressMapper;
    }

    @Override
    public List<UserAddress> list(Long userId) {
        return addressMapper.selectList(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .orderByDesc(UserAddress::getIsDefault)
                .orderByDesc(UserAddress::getUpdatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAddress create(Long userId, AddressForm form) {
        validate(form);
        Long count = addressMapper.selectCount(new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId));
        if (count != null && count >= MAX_ADDRESS) {
            throw new BizException("收货地址最多保存 20 条");
        }
        UserAddress address = new UserAddress();
        address.setUserId(userId);
        applyForm(address, form);
        boolean first = count == null || count == 0;
        boolean wantDefault = first || Boolean.TRUE.equals(form.getIsDefault());
        if (wantDefault) {
            clearDefault(userId);
        }
        address.setIsDefault(wantDefault ? 1 : 0);
        LocalDateTime now = LocalDateTime.now();
        address.setCreatedAt(now);
        address.setUpdatedAt(now);
        addressMapper.insert(address);
        return addressMapper.selectById(address.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAddress update(Long userId, Long id, AddressForm form) {
        UserAddress address = getOwned(userId, id);
        validate(form);
        applyForm(address, form);
        if (Boolean.TRUE.equals(form.getIsDefault())) {
            clearDefault(userId);
            address.setIsDefault(1);
        }
        address.setUpdatedAt(LocalDateTime.now());
        addressMapper.updateById(address);
        return addressMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long id) {
        UserAddress address = getOwned(userId, id);
        addressMapper.deleteById(id);
        if (address.getIsDefault() != null && address.getIsDefault() == 1) {
            List<UserAddress> rest = addressMapper.selectList(new LambdaQueryWrapper<UserAddress>()
                    .eq(UserAddress::getUserId, userId)
                    .orderByDesc(UserAddress::getUpdatedAt)
                    .last("LIMIT 1"));
            if (!rest.isEmpty()) {
                UserAddress next = rest.get(0);
                addressMapper.update(null, new LambdaUpdateWrapper<UserAddress>()
                        .eq(UserAddress::getId, next.getId())
                        .set(UserAddress::getIsDefault, 1)
                        .set(UserAddress::getUpdatedAt, LocalDateTime.now()));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long userId, Long id) {
        UserAddress address = getOwned(userId, id);
        clearDefault(userId);
        address.setIsDefault(1);
        address.setUpdatedAt(LocalDateTime.now());
        addressMapper.updateById(address);
    }

    private void clearDefault(Long userId) {
        addressMapper.update(null, new LambdaUpdateWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDefault, 1)
                .set(UserAddress::getIsDefault, 0));
    }

    private UserAddress getOwned(Long userId, Long id) {
        UserAddress address = addressMapper.selectById(id);
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException("收货地址不存在");
        }
        return address;
    }

    private void applyForm(UserAddress address, AddressForm form) {
        address.setReceiverName(form.getReceiverName().trim());
        address.setReceiverPhone(form.getReceiverPhone().trim());
        address.setProvince(form.getProvince() == null ? "" : form.getProvince().trim());
        address.setCity(form.getCity() == null ? "" : form.getCity().trim());
        address.setDistrict(form.getDistrict() == null ? "" : form.getDistrict().trim());
        address.setDetail(form.getDetail().trim());
    }

    private void validate(AddressForm form) {
        if (form == null) {
            throw new BizException("请填写收货地址");
        }
        if (!StringUtils.hasText(form.getReceiverName())) {
            throw new BizException("请填写收货人姓名");
        }
        if (!StringUtils.hasText(form.getReceiverPhone())
                || !form.getReceiverPhone().trim().matches("^1\\d{10}$")) {
            throw new BizException("请填写正确的收货人手机号");
        }
        if (!StringUtils.hasText(form.getDetail())) {
            throw new BizException("请填写详细地址");
        }
    }
}
