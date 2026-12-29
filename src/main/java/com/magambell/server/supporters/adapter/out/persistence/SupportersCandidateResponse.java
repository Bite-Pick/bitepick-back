package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import io.swagger.v3.oas.annotations.media.Schema;

public record SupportersCandidateResponse(
        String userId,
        String name,
        @Schema(description = "닉네임이 없는 회원이면 null")
        String nickName,
        String email,
        @Schema(description = "개인 추천코드. 아직 없는 고객이면 null이며, 팀에 등록할 때 발급한다.")
        String personalCode
) {
    public static SupportersCandidateResponse from(SupportersCandidateDTO dto) {
        return new SupportersCandidateResponse(dto.userId().toString(), dto.name(), dto.nickName(), dto.email(),
                dto.personalCode());
    }
}
