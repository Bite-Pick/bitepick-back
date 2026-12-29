package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.user.domain.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

public record SupportersTeamResponse(
        String teamId,
        String name,
        @Schema(description = "활동 시작 시각. 한국 시간 +09:00")
        OffsetDateTime startedAt,
        List<Member> members
) {
    public record Member(
            String userId,
            String name,
            @Schema(description = "닉네임이 없는 회원이면 null")
            String nickName,
            String email,
            String personalCode,
            @Schema(description = "탈퇴한 회원도 관리자가 제외할 때까지 소속을 유지한다.")
            UserStatus userStatus
    ) {
        private static Member from(SupportersTeamMemberDTO dto) {
            return new Member(dto.userId().toString(), dto.name(), dto.nickName(), dto.email(), dto.personalCode(),
                    dto.userStatus());
        }
    }

    public static SupportersTeamResponse from(SupportersTeamDTO dto) {
        return new SupportersTeamResponse(dto.teamId().toString(), dto.name(), KoreanTimeUtility.fromUtc(dto.startedAt()),
                dto.members().stream().map(Member::from).toList());
    }
}
