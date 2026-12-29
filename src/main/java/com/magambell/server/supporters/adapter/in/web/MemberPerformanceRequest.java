package com.magambell.server.supporters.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record MemberPerformanceRequest(
        @Schema(description = "1부터 시작하는 페이지 번호. 생략 시 1", example = "1")
        @Positive(message = "페이지 번호는 1 이상이어야 합니다.")
        Integer page,
        @Schema(description = "페이지 크기. 생략 시 20, 최대 100", example = "20")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size,
        @Schema(description = "조회할 팀 ID. 생략하면 활동 중인 모든 팀")
        Long teamId
) {
    public MemberPerformanceRequest {
        page = page == null ? 1 : page;
        size = size == null ? 20 : size;
    }
}
