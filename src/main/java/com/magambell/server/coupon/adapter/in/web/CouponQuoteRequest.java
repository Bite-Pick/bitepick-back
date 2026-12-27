package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CouponQuoteRequest(
        @NotNull(message = "상품을 선택해 주세요.")
        @Positive(message = "상품 ID는 양수여야 합니다.")
        Long goodsId,
        @NotNull(message = "수량을 입력해 주세요.")
        @Positive(message = "수량은 1개 이상이어야 합니다.")
        Integer quantity,
        @Schema(description = "보유 쿠폰 ID. 생략하면 쿠폰 미적용 금액을 조회")
        @Positive(message = "보유 쿠폰 ID는 양수여야 합니다.")
        Long memberCouponId
) {
    public CouponQuoteServiceRequest toService() {
        return new CouponQuoteServiceRequest(goodsId, quantity, memberCouponId);
    }
}
