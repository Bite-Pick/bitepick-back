package com.magambell.server.rewardcode.app.service;

import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.dto.RewardCouponDTO;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.app.port.out.PaymentQueryPort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.rewardcode.app.port.in.FirstOrderRewardUseCase;
import com.magambell.server.rewardcode.app.port.out.RewardGrantQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCancelReason;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.value.RewardIssueKey;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 픽업 완료와 분리된 트랜잭션으로 2차 보상을 지급한다. 지급에 실패해도 픽업 완료는 유지하고 보상만 다시 처리한다. */
@Service
public class FirstOrderRewardService implements FirstOrderRewardUseCase {

    private final RewardGrantQueryPort grantQueryPort;
    private final OrderQueryPort orderQueryPort;
    private final PaymentQueryPort paymentQueryPort;
    private final CouponRewardUseCase couponRewardUseCase;
    private final Clock clock;

    public FirstOrderRewardService(RewardGrantQueryPort grantQueryPort, OrderQueryPort orderQueryPort,
                                   PaymentQueryPort paymentQueryPort, CouponRewardUseCase couponRewardUseCase,
                                   @Qualifier("couponClock") Clock clock) {
        this.grantQueryPort = grantQueryPort;
        this.orderQueryPort = orderQueryPort;
        this.paymentQueryPort = paymentQueryPort;
        this.couponRewardUseCase = couponRewardUseCase;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findUnprocessedInviteeIds(Long afterInviteeId, int limit) {
        return grantQueryPort.findInviteeIdsWithCompletedOrder(afterInviteeId, limit);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processFirstOrder(Long inviteeId) {
        List<RewardGrant> found = grantQueryPort.findAwaitingFirstOrder(inviteeId);
        if (found.isEmpty()) {
            return;
        }
        // 이후 취소된 주문도 첫 완료 주문이다. 두 번째 주문으로 대신 지급하지 않는다.
        var firstOrder = orderQueryPort.findFirstCompletedOrder(inviteeId);
        if (firstOrder.isEmpty()) {
            return;
        }
        // 잠금 순서: 결제·주문 -> 지급 이력 -> 쿠폰 정책 -> 회원. 환불과 같은 결제를 먼저 잠가 지급과 회수가 엇갈리지 않게 한다.
        Payment payment = paymentQueryPort.findByMerchantUidWithLockAndRelations(firstOrder.get().merchantUid());
        grantQueryPort.lockAndRefresh(found);
        List<RewardGrant> grants = found.stream()
                .filter(grant -> grant.getStatus() == RewardGrantStatus.PENDING).toList();

        Long orderId = firstOrder.get().orderId();
        if (payment.getOrder().getOrderStatus() != OrderStatus.COMPLETED || !payment.isPaid()) {
            grants.forEach(grant -> grant.cancelForFirstOrder(RewardCancelReason.SOURCE_ORDER_CANCELED, orderId, now()));
            return;
        }
        issue(grants, inviteeId, orderId);
    }

    private void issue(List<RewardGrant> grants, Long inviteeId, Long orderId) {
        List<RewardCouponDTO> results = couponRewardUseCase.issuePromisedRewards(grants.stream()
                .map(grant -> new IssueRewardCouponServiceRequest(grant.getRecipientId(), grant.getCouponPolicyId(),
                        grant.getCouponPolicyVersionNumber(), CouponIssueSource.REFERRAL,
                        RewardIssueKey.referral(RewardStage.FIRST_ORDER, grant.getRecipientRole(), inviteeId)))
                .toList());
        for (int i = 0; i < grants.size(); i++) {
            RewardGrant grant = grants.get(i);
            RewardCouponDTO result = results.get(i);
            switch (result.outcome()) {
                case ISSUED, ALREADY_ISSUED -> grant.issueForFirstOrder(result.coupon().memberCouponId(), orderId, now());
                case RECIPIENT_UNAVAILABLE ->
                        grant.cancelForFirstOrder(RewardCancelReason.RECIPIENT_UNAVAILABLE, orderId, now());
                case COUPON_EXPIRED -> grant.cancelForFirstOrder(RewardCancelReason.COUPON_EXPIRED, orderId, now());
            }
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
}
