package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record CreateCouponPolicyRequest(
        @Schema(description = "등록 후 변경할 수 없다. 친구 추천·바이트픽 코드 보상에는 REPEATABLE만 사용할 수 있다.")
        @NotNull(message = "발급 방식을 선택해 주세요.")
        CouponIssuanceMode issuanceMode,
        @Valid
        @NotNull(message = "쿠폰 조건을 입력해 주세요.")
        CouponPolicyTermsRequest terms
) {
    public CreateCouponPolicyServiceRequest toService() {
        return new CreateCouponPolicyServiceRequest(issuanceMode, terms.toTerms());
    }
}
