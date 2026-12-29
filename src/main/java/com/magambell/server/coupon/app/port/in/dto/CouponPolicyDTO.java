package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import java.time.LocalDateTime;

/** versionCreatedAt은 다른 시각과 달리 서버 기본 시간대로 기록된 값이다. */
public record CouponPolicyDTO(Long policyId, Long policyVersionId, int versionNumber, boolean issuanceEnabled,
                               CouponIssuanceMode issuanceMode, CouponPolicyTerms terms,
                               LocalDateTime versionCreatedAt) {

    public static CouponPolicyDTO from(CouponPolicyVersion version) {
        var policy = version.getPolicy();
        return new CouponPolicyDTO(policy.getId(), version.getId(), version.getVersionNumber(),
                policy.isIssuanceEnabled(), policy.getIssuanceMode(), version.getTerms(), version.getCreatedAt());
    }
}
