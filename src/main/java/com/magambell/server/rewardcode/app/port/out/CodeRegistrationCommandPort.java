package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import java.util.List;

public interface CodeRegistrationCommandPort {

    /** 등록 이력, 추천 관계, 단계별 지급 이력을 함께 저장한다. 동시에 저장된 중복·상호 추천이면 DuplicateException이 발생한다. */
    void saveReferral(CodeRegistration registration, Referral referral, List<RewardGrant> grants);

    void savePromotion(CodeRegistration registration, RewardGrant grant);
}
