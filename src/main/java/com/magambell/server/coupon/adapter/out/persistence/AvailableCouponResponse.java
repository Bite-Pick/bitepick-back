package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.AvailableCouponDTO;

public record AvailableCouponResponse(MemberCouponResponse coupon, int discountAmount, int paymentAmount) {

    public static AvailableCouponResponse from(AvailableCouponDTO dto) {
        return new AvailableCouponResponse(MemberCouponResponse.from(dto.coupon()),
                dto.amounts().discountAmount(), dto.amounts().paymentAmount());
    }
}
