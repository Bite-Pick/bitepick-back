package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.rewardcode.app.port.out.RewardGrantQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.repository.RewardGrantRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;

@Adapter
@RequiredArgsConstructor
public class RewardGrantQueryAdapter implements RewardGrantQueryPort {

    private final RewardGrantRepository grantRepository;
    private final EntityManager entityManager;

    @Override
    public List<RewardGrant> findAwaitingFirstOrder(Long inviteeId) {
        return grantRepository.findByRegistrationRegistrantIdAndStageAndStatus(
                inviteeId, RewardStage.FIRST_ORDER, RewardGrantStatus.PENDING);
    }

    @Override
    public List<RewardGrant> findBySourceOrder(Long orderId) {
        return grantRepository.findBySourceOrderId(orderId);
    }

    @Override
    public void lockAndRefresh(List<RewardGrant> grants) {
        grants.stream().sorted(Comparator.comparing(RewardGrant::getId))
                .forEach(grant -> entityManager.refresh(grant, LockModeType.PESSIMISTIC_WRITE));
    }

    @Override
    public List<Long> findInviteeIdsWithCompletedOrder(Long afterInviteeId, int limit) {
        return grantRepository.findInviteeIdsWithCompletedOrder(afterInviteeId == null ? 0L : afterInviteeId,
                RewardStage.FIRST_ORDER, RewardGrantStatus.PENDING, Limit.of(limit));
    }
}
