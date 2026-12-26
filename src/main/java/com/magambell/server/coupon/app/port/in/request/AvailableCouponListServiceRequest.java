package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;

public record AvailableCouponListServiceRequest(Long goodsId, int quantity, int page, int size) {

    public AvailableCouponListServiceRequest {
        if (goodsId == null || goodsId <= 0 || quantity <= 0 || page < 1 || size < 1 || size > 100) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
    }
}
