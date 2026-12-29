package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.supporters.app.port.in.dto.SupportersMemberPerformanceDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.user.domain.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record SupportersMemberPerformanceResponse(
        String userId,
        String name,
        UserStatus userStatus,
        String personalCode,
        String teamId,
        String teamName,
        @Schema(description = "개인 추천코드로 가입한 친구 중 1차 보상이 지급된 추천 건수")
        long firstRewardCount,
        @Schema(description = "추천한 친구 중 2차 보상이 지급된 추천 건수. 환불로 회수한 건도 포함")
        long secondRewardCount
) {
    public static SupportersMemberPerformanceResponse from(SupportersMemberPerformanceDTO dto) {
        SupportersMemberSummaryDTO member = dto.member();
        return new SupportersMemberPerformanceResponse(member.userId().toString(), member.name(), member.userStatus(),
                member.personalCode(), member.teamId().toString(), member.teamName(),
                dto.rewardCount().first(), dto.rewardCount().second());
    }
}
