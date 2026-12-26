package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.domain.value.CouponDiscountResult;

public record CouponQuoteDTO(Long goodsId, int quantity, int unitPrice, Long memberCouponId,
                              CouponDiscountResult amounts) {
}
