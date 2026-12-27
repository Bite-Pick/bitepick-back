package com.magambell.server.rewardcode.app.service;

import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.request.RevokeRewardCouponServiceRequest;
import com.magambell.server.rewardcode.app.port.in.RewardRevocationUseCase;
import com.magambell.server.rewardcode.app.port.out.RewardGrantQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class RewardRevocationService implements RewardRevocationUseCase {

    private final RewardGrantQueryPort grantQueryPort;
    private final CouponRewardUseCase couponRewardUseCase;
    private final Clock clock;

    public RewardRevocationService(RewardGrantQueryPort grantQueryPort, CouponRewardUseCase couponRewardUseCase,
                                   @Qualifier("couponClock") Clock clock) {
        this.grantQueryPort = grantQueryPort;
        this.couponRewardUseCase = couponRewardUseCase;
        this.clock = clock;
    }

    @Override
    public void revokeForCanceledOrder(Long orderId) {
        List<RewardGrant> grants = grantQueryPort.findBySourceOrder(orderId);
        if (grants.isEmpty()) {
            return;
        }
        grantQueryPort.lockAndRefresh(grants);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        List<RevokeRewardCouponServiceRequest> revoked = grants.stream()
                .filter(grant -> grant.revoke(now))
                .map(grant -> new RevokeRewardCouponServiceRequest(grant.getRecipientId(), grant.getMemberCouponId()))
                .toList();
        couponRewardUseCase.revokeRewards(revoked);
    }
}
