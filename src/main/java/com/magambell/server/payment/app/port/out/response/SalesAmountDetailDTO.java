package com.magambell.server.payment.app.port.out.response;

import io.swagger.v3.oas.annotations.media.Schema;

/** 고객 결제액(totalAmount, monthlyAmount) = orderAmount - couponDiscountAmount. 할인액은 플랫폼·매장 부담액의 합이다. */
public record SalesAmountDetailDTO(
        @Schema(description = "쿠폰 할인 전 상품 주문 금액 합계")
        Long orderAmount,
        @Schema(description = "쿠폰 할인액 합계")
        Long couponDiscountAmount,
        @Schema(description = "쿠폰 할인액 중 플랫폼 부담액 합계")
        Long platformDiscountAmount,
        @Schema(description = "쿠폰 할인액 중 매장 부담액 합계")
        Long storeDiscountAmount
) {
    public static final SalesAmountDetailDTO EMPTY = new SalesAmountDetailDTO(0L, 0L, 0L, 0L);
}
