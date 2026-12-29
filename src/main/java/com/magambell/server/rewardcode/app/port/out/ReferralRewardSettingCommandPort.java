package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;

public interface ReferralRewardSettingCommandPort {

    /** 같은 버전이 동시에 저장됐으면 DuplicateException이 발생한다. */
    ReferralRewardSetting save(ReferralRewardSetting setting);
}
