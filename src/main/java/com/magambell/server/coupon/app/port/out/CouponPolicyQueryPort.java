package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;

public interface CouponPolicyQueryPort {

    CouponPolicy findById(Long policyId);

    CouponPolicy findByIdForUpdate(Long policyId);

    CouponPolicy findByIdForIssuance(Long policyId);

    CouponPolicyVersion findVersion(Long policyId, int versionNumber);

    CouponPolicyVersion findVersionForIssuance(Long policyId, int versionNumber);
}
