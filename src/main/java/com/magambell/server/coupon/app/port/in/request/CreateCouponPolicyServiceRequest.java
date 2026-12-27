package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;

public record CreateCouponPolicyServiceRequest(CouponIssuanceMode issuanceMode, CouponPolicyTerms terms) {
}
