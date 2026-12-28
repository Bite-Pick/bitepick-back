package com.magambell.server.rewardcode.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record RegisterRewardCodeRequest(
        @Schema(description = "바이트픽 발급 코드. 4~20자의 영문과 숫자이며 대소문자를 구분하지 않습니다.", example = "WELCOME2026")
        @NotBlank(message = "코드를 입력해 주세요.")
        String code
) {
}
