package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferralRewardSettingRepository extends JpaRepository<ReferralRewardSetting, Long> {
}
