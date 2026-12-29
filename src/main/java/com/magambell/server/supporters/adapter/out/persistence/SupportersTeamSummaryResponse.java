package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record SupportersTeamSummaryResponse(
        String teamId,
        String name,
        @Schema(description = "활동 시작 시각. 한국 시간 +09:00")
        OffsetDateTime startedAt,
        long memberCount
) {
    public static SupportersTeamSummaryResponse from(SupportersTeamSummaryDTO dto) {
        return new SupportersTeamSummaryResponse(dto.teamId().toString(), dto.name(),
                KoreanTimeUtility.fromUtc(dto.startedAt()), dto.memberCount());
    }
}
