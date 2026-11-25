package com.simpleshop.service;

import com.simpleshop.common.PageResult;
import lombok.Data;

import java.util.List;
import java.util.Map;

public interface OrderService {

    String create(Long userId, CreateRequest request);

    Map<String, Object> preview(Long userId, CreateRequest request);

    PageResult<Map<String, Object>> list(Long userId, Integer status, long page, long size);

    Map<String, Object> detail(Long userId, String orderNo);

    void cancel(Long userId, String orderNo, String reason);

    void applyCancel(Long userId, String orderNo, String reason);

    void updateAddress(Long userId, String orderNo, AddressChangeRequest request);

    void uploadProof(Long userId, String orderNo, String proofUrl);

    void notifyPaid(Long userId, String orderNo);

    void confirmReceipt(Long userId, String orderNo);

    @Data
    class CreateRequest {
        private Long productId;
        private Long skuId;
        private String specText;
        private Integer quantity;
        private Long addressId;
        private String remark;
        private List<Item> items;
        private List<Long> cartItemIds;
    }

    @Data
    class Item {
        private Long skuId;
        private Integer quantity;
    }

    @Data
    class CancelRequest {
        private String reason;
    }

    @Data
    class AddressChangeRequest {
        private Long addressId;
        private Boolean syncAddressBook;
        private String receiverName;
        private String receiverPhone;
        private String province;
        private String city;
        private String district;
        private String detail;
    }

    @Data
    class ProofRequest {
        private String proofUrl;
    }
}
