package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.app.port.in.PaymentUseCase;
import com.magambell.server.payment.app.port.in.dto.CreatePaymentDTO;
import com.magambell.server.payment.app.port.in.request.PortOneWebhookServiceRequest;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import com.magambell.server.rewardcode.app.port.in.FirstOrderRewardUseCase;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.app.port.in.SignupRewardUseCase;
import com.magambell.server.rewardcode.app.port.out.RewardGrantQueryPort;
import com.magambell.server.rewardcode.app.scheduler.FirstOrderRewardScheduler;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCancelReason;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 픽업 완료 API가 호출하는 실제 서비스부터 커밋 후 이벤트, 2차 보상 지급까지 연결해 검증한다. */
@SpringBootTest
@ActiveProfiles("test")
class FirstOrderRewardIntegrationTest {

    @Autowired private OrderUseCase orderUseCase;
    @Autowired private PaymentUseCase paymentUseCase;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private CouponQueryUseCase couponQueryUseCase;
    @Autowired private PersonalRewardCodeUseCase personalRewardCodeUseCase;
    @Autowired private SignupRewardUseCase signupRewardUseCase;
    @Autowired private FirstOrderRewardUseCase firstOrderRewardUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @SpyBean private RewardGrantQueryPort rewardGrantQueryPort;
    @MockBean private PortOnePort portOnePort;
    @MockBean private NotificationUseCase notificationUseCase;
    @MockBean(name = "couponClock") private Clock clock;

    private User owner;
    private User inviter;
    private User friend;
    private Goods goods;
    private CouponPolicyDTO inviterPolicy;
    private CouponPolicyDTO friendPolicy;

    @BeforeEach
    void setUp() {
        moveClock(ISSUED_AT);
        owner = user("owner", UserRole.OWNER);
        inviter = customer("inviter");
        friend = customer("friend");
        tx(() -> {
            entityManager.persist(owner);
            entityManager.persist(inviter);
            Store store = new RegisterStoreDTO("테스트 매장", "서울", 37.5, 127.0, "대표", "01012345678", "123123",
                    Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null).toEntity();
            owner.addStore(store);
            entityManager.persist(store);
            goods = Goods.create(new RegisterGoodsDTO("바이트백", ISSUED_AT, ISSUED_AT.plusHours(8),
                    100, 10000, 50, 5000, store, List.of()));
            store.addGoods(goods);
            entityManager.persist(goods);
        });
        inviterPolicy = createPolicy(1000);
        friendPolicy = createPolicy(500);
        tx(() -> entityManager.persist(ReferralRewardSetting.builder().versionNumber(1).enabled(true)
                .firstOrderInviterPolicyId(inviterPolicy.policyId()).firstOrderRegistrantPolicyId(friendPolicy.policyId())
                .build()));
        String code = personalRewardCodeUseCase.getMyCode(inviter.getId()).code();
        tx(() -> {
            entityManager.persist(friend);
            signupRewardUseCase.completeSignup(friend.getId(), code);
        });
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("RewardGrant", "Referral", "CodeRegistration", "RewardCode", "ReferralRewardSetting", "PaymentRefund",
                        "CouponHistory", "Payment", "OrderGoods", "Order", "MemberCoupon", "CouponPolicyVersion", "CouponPolicy",
                        "StockHistory", "Stock", "Goods", "Store", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("친구의 첫 주문 픽업이 완료되면 약속한 정책의 쿠폰을 양쪽에 한 번만 지급한다")
    void issuesRewardsForFirstCompletedOrderOnly() {
        Order first = acceptedOrder(friend);
        assertThat(count("MemberCoupon")).isZero();

        complete(first);
        complete(acceptedOrder(friend));
        firstOrderRewardUseCase.processFirstOrder(friend.getId());

        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertIssued(RewardRecipientRole.INVITER, inviter, inviterPolicy, first);
        assertIssued(RewardRecipientRole.REGISTRANT, friend, friendPolicy, first);
    }

    @Test
    @DisplayName("추천인이나 추천받지 않은 고객의 주문은 보상을 지급하지 않는다")
    void ignoresOtherCustomers() {
        complete(acceptedOrder(inviter));
        assertThat(count("MemberCoupon")).isZero();
        assertThat(firstOrderRewardUseCase.findUnprocessedInviteeIds(null, 10)).isEmpty();
    }

    @Test
    @DisplayName("등록 이후 정책이 바뀌거나 중단되고 발급 기간이 끝나도 등록 당시 정책 버전으로 지급한다")
    void keepsPromisedPolicyVersion() {
        policyUseCase.revisePolicy(inviterPolicy.policyId(), terms().discountValue(300).build());
        policyUseCase.changeIssuanceStatus(inviterPolicy.policyId(), false);
        moveClock(EXPIRES_AT.minusSeconds(1));

        complete(acceptedOrder(friend));

        RewardGrant grant = grant(RewardRecipientRole.INVITER);
        assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
        assertThat(discountValue(grant.getMemberCouponId())).isEqualTo(1000);
    }

    @Test
    @DisplayName("고정 만료일이 이미 지난 쿠폰은 지급하지 않고 종료한다")
    void closesExpiredReward() {
        moveClock(EXPIRES_AT);
        complete(acceptedOrder(friend));

        assertThat(grants()).allSatisfy(grant -> {
            assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.CANCELED);
            assertThat(grant.getCancelReason()).isEqualTo(RewardCancelReason.COUPON_EXPIRED);
        });
        assertThat(count("MemberCoupon")).isZero();
    }

    @Test
    @DisplayName("추천인이 탈퇴했으면 추천인 보상만 종료하고 친구에게는 지급한다")
    void issuesToRemainingRecipient() {
        tx(() -> entityManager.find(User.class, inviter.getId()).withdraw());
        Order order = acceptedOrder(friend);
        complete(order);

        assertThat(grant(RewardRecipientRole.INVITER).getCancelReason()).isEqualTo(RewardCancelReason.RECIPIENT_UNAVAILABLE);
        assertIssued(RewardRecipientRole.REGISTRANT, friend, friendPolicy, order);
    }

    @Test
    @DisplayName("지급에 실패해도 픽업 완료는 유지하고 배치가 한 번만 다시 지급한다")
    void retriesFailedRewardWithoutRevertingPickup() {
        failRewards();
        Order order = acceptedOrder(friend);
        complete(order);

        assertThat(status(order)).isEqualTo(OrderStatus.COMPLETED);
        assertThat(grants()).extracting(RewardGrant::getStatus).containsOnly(RewardGrantStatus.PENDING);

        reset(rewardGrantQueryPort);
        var scheduler = new FirstOrderRewardScheduler(firstOrderRewardUseCase);
        scheduler.processMissedRewards();
        scheduler.processMissedRewards();

        assertIssued(RewardRecipientRole.INVITER, inviter, inviterPolicy, order);
        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertThat(firstOrderRewardUseCase.findUnprocessedInviteeIds(null, 10)).isEmpty();
    }

    @Test
    @DisplayName("지급 전에 첫 완료 주문이 환불되면 지급하지 않고, 다음 주문으로도 지급하지 않는다")
    void closesRewardWhenFirstOrderWasRefunded() {
        failRewards();
        Order first = acceptedOrder(friend);
        complete(first);
        refundExternally(first);
        reset(rewardGrantQueryPort);

        complete(acceptedOrder(friend));

        assertThat(count("MemberCoupon")).isZero();
        assertThat(grants()).allSatisfy(grant -> {
            assertThat(grant.getCancelReason()).isEqualTo(RewardCancelReason.SOURCE_ORDER_CANCELED);
            assertThat(grant.getSourceOrderId()).isEqualTo(first.getId());
        });
    }

    @RepeatedTest(3)
    @DisplayName("픽업 완료 직후 지급과 배치가 동시에 실행돼도 한 번만 지급한다")
    void issuesOnceForConcurrentProcessing() throws Exception {
        failRewards();
        complete(acceptedOrder(friend));
        reset(rewardGrantQueryPort);

        runTogether(() -> firstOrderRewardUseCase.processFirstOrder(friend.getId()),
                () -> firstOrderRewardUseCase.processFirstOrder(friend.getId()));

        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertThat(grants()).extracting(RewardGrant::getStatus).containsOnly(RewardGrantStatus.ISSUED);
    }

    @Test
    @DisplayName("첫 완료 주문이 환불되면 양쪽 2차 쿠폰을 회수하고, 다음 주문을 완료해도 다시 지급하지 않는다")
    void revokesRewardsWhenSourceOrderIsRefunded() {
        Order first = acceptedOrder(friend);
        complete(first);

        refundExternally(first);
        refundExternally(first);
        complete(acceptedOrder(friend));

        assertThat(grants()).extracting(RewardGrant::getStatus).containsOnly(RewardGrantStatus.REVOKED);
        assertThat(grants()).allSatisfy(grant -> assertThat(couponStatus(grant)).isEqualTo(MemberCouponStatus.REVOKED));
        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertThat(couponQueryUseCase.getMemberCoupons(new MemberCouponListServiceRequest(1, 10, null), friend.getId())
                .coupons()).isEmpty();
        assertThat(couponQueryUseCase.getMemberCoupons(
                new MemberCouponListServiceRequest(1, 10, MemberCouponStatus.REVOKED), friend.getId()).coupons()).hasSize(1);
    }

    @Test
    @DisplayName("근거 주문이 아닌 주문의 환불은 2차 쿠폰에 영향을 주지 않는다")
    void keepsRewardsWhenOtherOrderIsRefunded() {
        complete(acceptedOrder(friend));
        Order second = acceptedOrder(friend);
        complete(second);

        refundExternally(second);

        assertThat(grants()).extracting(RewardGrant::getStatus).containsOnly(RewardGrantStatus.ISSUED);
        assertThat(grants()).allSatisfy(grant -> assertThat(couponStatus(grant)).isEqualTo(MemberCouponStatus.AVAILABLE));
    }

    @Test
    @DisplayName("이미 주문에 사용한 2차 쿠폰은 그 주문의 할인을 유지하고, 그 주문이 취소될 때 회수한다")
    void revokesUsedCouponWhenItsOrderIsCanceled() {
        Order first = acceptedOrder(friend);
        complete(first);
        RewardGrant grant = grant(RewardRecipientRole.INVITER);
        var created = orderUseCase.createOrder(new CreateOrderServiceRequest(goods.getId(), 1, 5000,
                ISSUED_AT.plusHours(1), null, grant.getMemberCouponId()), inviter.getId(), ISSUED_AT);
        assertThat(created.totalAmount()).isEqualTo(4000);
        paymentResult(created.merchantUid(), 4000, PaymentStatus.PAID);

        refundExternally(first);
        assertThat(couponStatus(grant)).isEqualTo(MemberCouponStatus.USED);
        assertThat(couponStatus(grant(RewardRecipientRole.REGISTRANT))).isEqualTo(MemberCouponStatus.REVOKED);

        paymentResult(created.merchantUid(), 4000, PaymentStatus.CANCELLED);
        assertThat(couponStatus(grant)).isEqualTo(MemberCouponStatus.REVOKED);
    }

    @RepeatedTest(3)
    @DisplayName("환불과 2차 지급이 동시에 처리돼도 사용할 수 있는 쿠폰이 남지 않는다")
    void leavesNoUsableCouponForConcurrentRefund() throws Exception {
        failRewards();
        Order first = acceptedOrder(friend);
        complete(first);
        reset(rewardGrantQueryPort);

        runTogether(() -> firstOrderRewardUseCase.processFirstOrder(friend.getId()), () -> refundExternally(first));

        assertThat(grants()).extracting(RewardGrant::getStatus)
                .doesNotContain(RewardGrantStatus.PENDING, RewardGrantStatus.ISSUED);
        assertThat(entityManager.createQuery("select count(c) from MemberCoupon c where c.status <> :revoked", Long.class)
                .setParameter("revoked", MemberCouponStatus.REVOKED).getSingleResult()).isZero();
    }

    private MemberCouponStatus couponStatus(RewardGrant grant) {
        return entityManager.createQuery("select c.status from MemberCoupon c where c.id = :id", MemberCouponStatus.class)
                .setParameter("id", grant.getMemberCouponId()).getSingleResult();
    }

    private void assertIssued(RewardRecipientRole role, User recipient, CouponPolicyDTO policy, Order sourceOrder) {
        assertThat(grant(role)).satisfies(grant -> {
            assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
            assertThat(grant.getSourceOrderId()).isEqualTo(sourceOrder.getId());
            MemberCoupon coupon = entityManager.find(MemberCoupon.class, grant.getMemberCouponId());
            assertThat(coupon.getUser().getId()).isEqualTo(recipient.getId());
            assertThat(coupon.getPolicy().getId()).isEqualTo(policy.policyId());
        });
    }

    private Order acceptedOrder(User orderer) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Order order = new CreateOrderDTO(entityManager.find(User.class, orderer.getId()),
                    entityManager.find(Goods.class, goods.getId()), 1, 5000, ISSUED_AT.plusHours(1), "").toOrder();
            order.accepted();
            entityManager.persist(order);
            Payment payment = new CreatePaymentDTO(order, 5000, PaymentStatus.PAID).toPayment();
            entityManager.persist(payment);
            return order;
        });
    }

    private void failRewards() {
        doThrow(new IllegalStateException("일시 오류")).when(rewardGrantQueryPort).lockAndRefresh(any());
    }

    private void complete(Order order) {
        orderUseCase.completedOrder(order.getId(), owner.getId());
    }

    /** 결제사 콘솔에서 완료 주문을 전액 취소했을 때 도착하는 결과를 재현한다. */
    private void refundExternally(Order order) {
        paymentResult("ORDER_" + order.getId(), 5000, PaymentStatus.CANCELLED);
        assertThat(status(order)).isEqualTo(OrderStatus.CANCELED);
    }

    private void paymentResult(String merchantUid, int amount, PaymentStatus status) {
        when(portOnePort.getPaymentById(merchantUid)).thenReturn(new PortOnePaymentResponse(merchantUid, "tx", "store",
                status, OffsetDateTime.now(), new PortOnePaymentResponse.Method("card", null, null),
                new PortOnePaymentResponse.Amount(amount, status == PaymentStatus.CANCELLED ? amount : 0)));
        paymentUseCase.webhook(new PortOneWebhookServiceRequest(status, null, null, merchantUid, null, null));
    }

    private OrderStatus status(Order order) {
        return entityManager.createQuery("select o.orderStatus from Order o where o.id = :id", OrderStatus.class)
                .setParameter("id", order.getId()).getSingleResult();
    }

    private int discountValue(Long couponId) {
        return entityManager.createQuery("select v.terms.discountValue from MemberCoupon c join c.policyVersion v where c.id = :id",
                Integer.class).setParameter("id", couponId).getSingleResult();
    }

    private RewardGrant grant(RewardRecipientRole role) {
        return grants().stream().filter(grant -> grant.getRecipientRole() == role).findFirst().orElseThrow();
    }

    private List<RewardGrant> grants() {
        return entityManager.createQuery("from RewardGrant where stage = :stage", RewardGrant.class)
                .setParameter("stage", RewardStage.FIRST_ORDER).getResultList();
    }

    private long count(String entity) {
        return entityManager.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult();
    }

    private CouponPolicyDTO createPolicy(int discount) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().discountValue(discount).build()));
    }

    private void moveClock(LocalDateTime utc) {
        when(clock.instant()).thenReturn(utc.toInstant(ZoneOffset.UTC));
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private void runTogether(Runnable first, Runnable second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream().map(action -> executor.submit((Callable<Void>) () -> {
                barrier.await(5, TimeUnit.SECONDS);
                action.run();
                return null;
            })).toList();
            for (var future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        }
    }
}
