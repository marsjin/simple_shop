package com.simpleshop.service;

import com.simpleshop.entity.UserAddress;
import lombok.Data;

import java.util.List;

public interface AddressService {

    List<UserAddress> list(Long userId);

    UserAddress create(Long userId, AddressForm form);

    UserAddress update(Long userId, Long id, AddressForm form);

    void delete(Long userId, Long id);

    void setDefault(Long userId, Long id);

    @Data
    class AddressForm {
        private String receiverName;
        private String receiverPhone;
        private String province;
        private String city;
        private String district;
        private String detail;
        private Boolean isDefault;
    }
}
