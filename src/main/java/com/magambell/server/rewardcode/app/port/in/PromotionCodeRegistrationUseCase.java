package com.magambell.server.rewardcode.app.port.in;

import com.magambell.server.rewardcode.app.port.in.dto.CodeRegistrationDTO;

public interface PromotionCodeRegistrationUseCase {

    /** 바이트픽 발급 코드를 등록하고 쿠폰을 지급한다. 이미 등록한 코드이면 추가로 지급하지 않고 기존 결과를 반환한다. */
    CodeRegistrationDTO register(Long userId, String code);
}
