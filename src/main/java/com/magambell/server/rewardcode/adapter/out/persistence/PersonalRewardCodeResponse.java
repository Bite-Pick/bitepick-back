package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.rewardcode.app.port.in.dto.PersonalRewardCodeDTO;
import io.swagger.v3.oas.annotations.media.Schema;

public record PersonalRewardCodeResponse(
        @Schema(description = "친구에게 공유할 개인 추천코드. 8자리 영문 대문자와 숫자", example = "AB2CD3EF")
        String code
) {
    public static PersonalRewardCodeResponse from(PersonalRewardCodeDTO dto) {
        return new PersonalRewardCodeResponse(dto.code());
    }
}
