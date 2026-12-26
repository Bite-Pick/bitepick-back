package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;

public record MemberCouponListServiceRequest(int page, int size, MemberCouponStatus status) {

    public MemberCouponListServiceRequest {
        if (page < 1 || size < 1 || size > 100) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
    }
}
