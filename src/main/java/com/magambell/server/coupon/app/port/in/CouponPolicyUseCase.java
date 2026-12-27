package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;

public interface CouponPolicyUseCase {

    CouponPolicyDTO createPolicy(CreateCouponPolicyServiceRequest request);

    CouponPolicyDTO revisePolicy(Long policyId, CouponPolicyTerms terms);

    CouponPolicyDTO getPolicy(Long policyId);

    CouponPolicyDTO getPolicyVersion(Long policyId, int versionNumber);

    void changeIssuanceStatus(Long policyId, boolean enabled);
}
