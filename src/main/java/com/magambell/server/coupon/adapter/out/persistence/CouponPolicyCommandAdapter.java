package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.coupon.app.port.out.CouponPolicyCommandPort;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.repository.CouponPolicyRepository;
import com.magambell.server.coupon.domain.repository.CouponPolicyVersionRepository;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class CouponPolicyCommandAdapter implements CouponPolicyCommandPort {

    private final CouponPolicyRepository policyRepository;
    private final CouponPolicyVersionRepository versionRepository;

    @Override
    public CouponPolicy savePolicy(CouponPolicy policy) {
        return policyRepository.save(policy);
    }

    @Override
    public CouponPolicyVersion saveVersion(CouponPolicyVersion version) {
        return versionRepository.save(version);
    }
}
