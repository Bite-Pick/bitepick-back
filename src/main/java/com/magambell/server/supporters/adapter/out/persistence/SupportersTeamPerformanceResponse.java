package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.supporters.app.port.in.dto.SupportersTeamPerformanceDTO;
import io.swagger.v3.oas.annotations.media.Schema;

public record SupportersTeamPerformanceResponse(
        String teamId,
        String teamName,
        @Schema(description = "현재 소속 회원의 1차 보상 횟수 합계")
        long firstRewardCount,
        @Schema(description = "현재 소속 회원의 2차 보상 횟수 합계")
        long secondRewardCount
) {
    public static SupportersTeamPerformanceResponse from(SupportersTeamPerformanceDTO dto) {
        return new SupportersTeamPerformanceResponse(dto.team().teamId().toString(), dto.team().name(),
                dto.rewardCount().first(), dto.rewardCount().second());
    }
}
