package com.magambell.server.coupon.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChangeCouponIssuanceRequest(
        @Schema(description = "true면 신규 발급 재개, false면 중단")
        @NotNull(message = "신규 발급 여부를 선택해 주세요.")
        Boolean enabled
) {
}
