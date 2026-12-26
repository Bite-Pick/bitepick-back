package com.magambell.server.coupon.domain.value;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;

/** 쿠폰 적용 전 상품 판매가 합계. 기존 주문·결제 금액의 int 범위를 넘기지 않는다. */
public record CouponOrderAmount(int value) {

    public CouponOrderAmount {
        if (value < 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_TOTAL_PRICE);
        }
    }

    public static CouponOrderAmount from(Integer unitPrice, int quantity) {
        if (unitPrice == null || unitPrice < 0 || quantity <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_TOTAL_PRICE);
        }
        try {
            return new CouponOrderAmount(Math.multiplyExact(unitPrice, quantity));
        } catch (ArithmeticException e) {
            throw new InvalidRequestException(ErrorCode.INVALID_TOTAL_PRICE);
        }
    }
}
