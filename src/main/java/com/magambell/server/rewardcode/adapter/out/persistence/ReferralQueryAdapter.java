package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.rewardcode.app.port.out.ReferralQueryPort;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.repository.ReferralRepository;
import com.magambell.server.rewardcode.domain.repository.ReferralRewardSettingRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class ReferralQueryAdapter implements ReferralQueryPort {

    private final ReferralRepository referralRepository;
    private final ReferralRewardSettingRepository settingRepository;

    @Override
    public boolean existsByInvitee(Long inviteeId) {
        return referralRepository.existsByInviteeId(inviteeId);
    }

    @Override
    public boolean existsBetween(Long firstMemberId, Long secondMemberId) {
        return referralRepository.existsByMemberLowIdAndMemberHighId(
                Math.min(firstMemberId, secondMemberId), Math.max(firstMemberId, secondMemberId));
    }

    @Override
    public Optional<ReferralRewardSetting> findLatestSetting() {
        return settingRepository.findFirstByOrderByVersionNumberDesc();
    }
}
