package com.magambell.server.rewardcode.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChangePromotionCodeStatusRequest(
        @Schema(description = "true면 신규 등록 허용, false면 중단")
        @NotNull(message = "코드 활성 여부를 선택해 주세요.")
        Boolean active
) {
}
