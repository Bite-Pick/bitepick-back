package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;

public interface CouponPolicyCommandPort {

    CouponPolicy savePolicy(CouponPolicy policy);

    CouponPolicyVersion saveVersion(CouponPolicyVersion version);
}
