package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardGrantRepository extends JpaRepository<RewardGrant, Long> {

    Optional<RewardGrant> findByRegistrationIdAndStageAndRecipientRole(Long registrationId, RewardStage stage,
                                                                       RewardRecipientRole recipientRole);
}
