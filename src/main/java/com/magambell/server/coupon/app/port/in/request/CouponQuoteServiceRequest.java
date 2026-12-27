package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;

public record CouponQuoteServiceRequest(Long goodsId, int quantity, Long memberCouponId) {

    public CouponQuoteServiceRequest {
        if (goodsId == null || goodsId <= 0 || quantity <= 0 || (memberCouponId != null && memberCouponId <= 0)) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
    }
}
