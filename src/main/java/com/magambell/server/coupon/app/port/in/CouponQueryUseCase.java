package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;

public interface CouponQueryUseCase {

    MemberCouponPageDTO getMemberCoupons(MemberCouponListServiceRequest request, Long userId);
}
