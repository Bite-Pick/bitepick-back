package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;

public record CouponQuoteResponse(String goodsId, int quantity, int unitPrice, String memberCouponId,
                                   int orderAmount, int discountAmount, int paymentAmount) {

    public static CouponQuoteResponse from(CouponQuoteDTO dto) {
        return new CouponQuoteResponse(dto.goodsId().toString(), dto.quantity(), dto.unitPrice(),
                dto.memberCouponId() == null ? null : dto.memberCouponId().toString(),
                dto.amounts().orderAmount(), dto.amounts().discountAmount(), dto.amounts().paymentAmount());
    }
}
