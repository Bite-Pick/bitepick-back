package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import io.swagger.v3.oas.annotations.media.Schema;

public record LinkedCouponPolicyResponse(
        String policyId,
        @Schema(description = "현재 최신 버전의 제목")
        String title,
        @Schema(description = "false면 신규 발급이 중단되어 이 정책을 쓰는 새 등록이 거절된다.")
        boolean issuanceEnabled
) {
    public static LinkedCouponPolicyResponse from(CouponPolicyDTO policy) {
        return policy == null ? null : new LinkedCouponPolicyResponse(policy.policyId().toString(),
                policy.terms().getTitle(), policy.issuanceEnabled());
    }
}
