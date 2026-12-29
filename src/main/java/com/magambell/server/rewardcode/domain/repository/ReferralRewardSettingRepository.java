package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferralRewardSettingRepository extends JpaRepository<ReferralRewardSetting, Long> {

    Optional<ReferralRewardSetting> findFirstByOrderByVersionNumberDesc();

    Optional<ReferralRewardSetting> findByVersionNumber(int versionNumber);

    Page<ReferralRewardSetting> findAllByOrderByVersionNumberDesc(Pageable pageable);
}
