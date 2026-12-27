package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;

public record CouponPolicyDTO(Long policyId, Long policyVersionId, int versionNumber, boolean issuanceEnabled,
                               CouponIssuanceMode issuanceMode, CouponPolicyTerms terms) {

    public static CouponPolicyDTO from(CouponPolicyVersion version) {
        var policy = version.getPolicy();
        return new CouponPolicyDTO(policy.getId(), version.getId(), version.getVersionNumber(),
                policy.isIssuanceEnabled(), policy.getIssuanceMode(), version.getTerms());
    }
}
