package com.magambell.server.rewardcode.app.port.in;

import com.magambell.server.rewardcode.app.port.in.dto.PersonalRewardCodeDTO;

public interface PersonalRewardCodeUseCase {

    /** 고객의 개인 추천코드를 반환한다. 아직 없는 기존 회원이면 발급해 반환한다. */
    PersonalRewardCodeDTO getMyCode(Long userId);
}
