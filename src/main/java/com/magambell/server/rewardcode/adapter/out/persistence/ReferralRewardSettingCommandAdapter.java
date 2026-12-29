package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.rewardcode.app.port.out.ReferralRewardSettingCommandPort;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.repository.ReferralRewardSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

@Adapter
@RequiredArgsConstructor
public class ReferralRewardSettingCommandAdapter implements ReferralRewardSettingCommandPort {

    private final ReferralRewardSettingRepository settingRepository;

    @Override
    public ReferralRewardSetting save(ReferralRewardSetting setting) {
        try {
            return settingRepository.saveAndFlush(setting);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateException(ErrorCode.REFERRAL_REWARD_SETTING_CONFLICT);
        }
    }
}
