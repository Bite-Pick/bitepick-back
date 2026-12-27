package com.magambell.server.coupon.domain.value;

/** 실제 할인액과 비용 부담액의 합계를 보존하는 계산 결과. 저장은 주문 연동 단계에서 수행한다. */
public record CouponDiscountResult(int orderAmount, int discountAmount, int paymentAmount,
                                    int platformDiscountAmount, int storeDiscountAmount) {

    public CouponDiscountResult {
        if (orderAmount < 0 || discountAmount < 0 || discountAmount > orderAmount
                || paymentAmount != orderAmount - discountAmount
                || platformDiscountAmount < 0 || storeDiscountAmount < 0
                || (long) platformDiscountAmount + storeDiscountAmount != discountAmount) {
            throw new IllegalArgumentException("쿠폰 할인액·결제액·비용 부담액의 합계가 일치하지 않습니다.");
        }
    }

    public static CouponDiscountResult withoutCoupon(int orderAmount) {
        return new CouponDiscountResult(orderAmount, 0, orderAmount, 0, 0);
    }
}
