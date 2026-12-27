package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RewardGrantRepository extends JpaRepository<RewardGrant, Long> {

    Optional<RewardGrant> findByRegistrationIdAndStageAndRecipientRole(Long registrationId, RewardStage stage,
                                                                       RewardRecipientRole recipientRole);

    List<RewardGrant> findByRegistrationRegistrantIdAndStageAndStatus(Long registrantId, RewardStage stage,
                                                                      RewardGrantStatus status);

    List<RewardGrant> findBySourceOrderId(Long sourceOrderId);

    @Query("select distinct r.registrantId from RewardGrant g join g.registration r "
            + "where g.stage = :stage and g.status = :status and r.registrantId > :afterInviteeId "
            + "and exists (select 1 from Order o where o.user.id = r.registrantId and o.completedAt is not null) "
            + "order by r.registrantId")
    List<Long> findInviteeIdsWithCompletedOrder(@Param("afterInviteeId") Long afterInviteeId,
                                                @Param("stage") RewardStage stage,
                                                @Param("status") RewardGrantStatus status, Limit limit);
}
