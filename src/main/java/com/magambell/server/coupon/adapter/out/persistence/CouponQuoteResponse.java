package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;

public record CouponQuoteResponse(Long goodsId, int quantity, int unitPrice, Long memberCouponId,
                                   int orderAmount, int discountAmount, int paymentAmount) {

    public static CouponQuoteResponse from(CouponQuoteDTO dto) {
        return new CouponQuoteResponse(dto.goodsId(), dto.quantity(), dto.unitPrice(), dto.memberCouponId(),
                dto.amounts().orderAmount(), dto.amounts().discountAmount(), dto.amounts().paymentAmount());
    }
}
