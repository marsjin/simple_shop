package com.simpleshop.service;

import com.simpleshop.common.PageResult;
import lombok.Data;

import java.util.Map;

public interface AdminOrderService {

    PageResult<Map<String, Object>> list(Integer status, String keyword, String orderNo,
                                        String startTime, String endTime, long page, long size);

    Map<String, Object> statusCounts();

    Map<String, Object> detail(String orderNo);

    void confirmPayment(String orderNo);

    void rejectProof(String orderNo, String reason);

    void ship(String orderNo, ShipRequest request);

    void updateTracking(String orderNo, ShipRequest request);

    void cancel(String orderNo, String reason);

    void updateRemark(String orderNo, String adminRemark);

    @Data
    class ShipRequest {
        private String trackingCompany;
        private String trackingNo;
    }

    @Data
    class ReasonRequest {
        private String reason;
    }

    @Data
    class RemarkRequest {
        private String adminRemark;
    }
}
