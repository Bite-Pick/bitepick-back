package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;

public interface CodeRegistrationCommandPort {

    /** 등록 이력과 추천 관계를 저장한다. 동시에 저장된 중복·상호 추천이면 DuplicateException이 발생한다. */
    void saveReferral(CodeRegistration registration, Referral referral);
}
