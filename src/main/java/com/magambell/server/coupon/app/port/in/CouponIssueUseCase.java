package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.IssuedCouponDTO;
import com.magambell.server.coupon.app.port.in.request.IssueCouponServiceRequest;

public interface CouponIssueUseCase {

    IssuedCouponDTO issueCoupon(IssueCouponServiceRequest request);
}
