package com.magambell.server.order.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.magambell.server.payment.domain.enums.RefundStatus;
import com.magambell.server.payment.app.port.in.request.PaymentRedirectPaidServiceRequest;
import com.magambell.server.common.exception.LatePaymentRefundedException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.adapter.out.persistence.CouponReservationQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.app.service.CouponReservationService;
import com.magambell.server.coupon.app.service.CouponPaymentService;
import com.magambell.server.payment.app.service.PaymentService;
import com.magambell.server.payment.app.service.PaymentRefundService;
import com.magambell.server.payment.adapter.out.persistence.PaymentRefundJournalAdapter;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.coupon.app.service.CouponCancellationService;
import com.magambell.server.rewardcode.app.port.in.RewardRevocationUseCase;
import com.magambell.server.stock.app.service.StockService;
import com.magambell.server.stock.adapter.out.persistence.StockQueryAdapter;
import com.magambell.server.stock.adapter.out.persistence.StockCommandAdapter;
import com.magambell.server.order.app.port.in.request.RejectOrderServiceRequest;
import com.magambell.server.order.domain.enums.RejectReason;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;

import com.magambell.server.payment.app.service.PaymentCompleteService;
import com.magambell.server.payment.adapter.out.persistence.PaymentQueryAdapter;
import com.magambell.server.payment.app.port.in.PaymentUseCase;
import com.magambell.server.payment.app.port.in.request.PortOneWebhookServiceRequest;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import java.time.OffsetDateTime;
import static org.mockito.Mockito.doThrow;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.goods.adapter.out.persistence.GoodsQueryAdapter;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.adapter.out.persistence.OrderCommandAdapter;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.app.port.out.response.CreateOrderResponseDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.adapter.out.persistence.PaymentCommandAdapter;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.app.port.out.StoreQueryPort;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.magambell.server.payment.app.service.PaymentReconciliationService;
import com.magambell.server.payment.app.port.in.PaymentReconciliationUseCase;
import com.magambell.server.payment.app.port.out.PaymentReconciliationQueryPort;
import com.magambell.server.payment.adapter.out.persistence.PaymentReconciliationQueryAdapter;
import com.magambell.server.payment.app.scheduler.PaymentReconciliationScheduler;
import com.magambell.server.goods.domain.enums.SaleStatus;
import java.time.LocalDateTime;
import static org.mockito.Mockito.clearInvocations;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, OrderService.class, OrderCommandAdapter.class,
        PaymentCommandAdapter.class, CouponReservationService.class, CouponReservationQueryAdapter.class,
        MemberCouponCommandAdapter.class, GoodsQueryAdapter.class, UserQueryAdapter.class,
        PaymentService.class, PaymentCompleteService.class, PaymentQueryAdapter.class, CouponPaymentService.class,
        OrderCancellationService.class, PaymentRefundService.class, PaymentRefundJournalAdapter.class,
        CouponCancellationService.class, StockService.class, StockCommandAdapter.class, StockQueryAdapter.class,
        PaymentReconciliationService.class, PaymentReconciliationQueryAdapter.class})
class PaymentReconciliationIntegrationTest {
    private static final LocalDateTime NOW = ISSUED_AT.plusMinutes(40);
    private static final LocalDateTime PENDING_BEFORE = NOW.minusMinutes(30);
    private static final LocalDateTime RETRY_BEFORE = NOW.minusMinutes(5);
    private static final LocalDateTime LATE_AFTER = NOW.minusMinutes(120);
    private static final LocalDateTime OLD = ISSUED_AT.minusDays(1);

    @Autowired private EntityManager entityManager;
    @Autowired private OrderUseCase orderUseCase;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PaymentUseCase paymentUseCase;
    @Autowired private PaymentReconciliationUseCase reconciliation;
    @Autowired private PaymentReconciliationQueryPort reconciliationQuery;
    @Autowired private StockService stockService;
    @MockBean private RewardRevocationUseCase rewardRevocationUseCase;
    @MockBean private OrderQueryPort orderQueryPort;
    @MockBean private StoreQueryPort storeQueryPort;
    @MockBean private PortOnePort portOnePort;
    @MockBean private NotificationUseCase notificationUseCase;
    @MockBean(name = "couponClock") private Clock clock;
    private User customer;
    private User owner;
    private Goods goods;
    private MemberCoupon coupon;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW.toInstant(ZoneOffset.UTC));
        tx(this::createFixtures);
        when(orderQueryPort.findWithAllById(anyLong()))
                .thenAnswer(i -> entityManager.find(Order.class, i.getArgument(0, Long.class)));
        when(orderQueryPort.findOwnerWithAllById(anyLong()))
                .thenAnswer(i -> entityManager.find(Order.class, i.getArgument(0, Long.class)));
    }

    private void createFixtures() {
        customer = customer("customer");
        owner = user("owner", UserRole.OWNER);
        entityManager.persist(customer);
        entityManager.persist(owner);
        Store store = new RegisterStoreDTO("테스트 매장", "서울", 37.5, 127.0, "대표", "01012345678", "123123",
                Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null).toEntity();
        owner.addStore(store);
        entityManager.persist(store);
        goods = Goods.create(new RegisterGoodsDTO("바이트백", ISSUED_AT, ISSUED_AT.plusHours(8),
                100, 10000, 45, 5555, store, List.of()));
        store.addGoods(goods);
        entityManager.persist(goods);
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 10000, 45, 5555, null, SaleStatus.ON);
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER);
        entityManager.persist(policy);
        var version = policy.createVersion(terms().discountValue(1001).costBearer(CouponCostBearer.SHARED)
                .platformSharePercent(70).storeSharePercent(30).build());
        entityManager.persist(version);
        coupon = MemberCoupon.create(customer, version, CouponIssueSource.MANUAL, "fixture", ISSUED_AT, EXPIRES_AT);
        entityManager.persist(coupon);
        entityManager.flush();
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> {
            for (String name : List.of("PaymentRefund", "CouponHistory", "Payment", "OrderGoods", "Order", "MemberCoupon",
                    "CouponPolicyVersion", "CouponPolicy", "StockHistory", "Stock", "Goods", "Store", "User")) {
                entityManager.createQuery("delete from " + name).executeUpdate();
            }
        });
    }

    @Test
    @DisplayName("성공 알림이 누락된 오래된 결제는 주문 가능 조건을 확인해 한 번만 확정한다")
    void confirmsDelayedSuccessOnce() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.PAID, OrderStatus.PAID, MemberCouponStatus.USED, 98);
        tx(() -> assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getHistories())
                .filteredOn(h -> h.getHistoryType() == CouponHistoryType.USED).hasSize(1));
        verify(notificationUseCase, times(1)).notifyPaidOrder(any());
    }

    @Test
    @DisplayName("대기 시간이 지난 뒤 결제사에서도 미결제이면 주문을 종료하고 지난 기한은 연장하지 않고 예약을 해제한다")
    void closesUnpaidOrder() {
        var created = create(coupon.getId());
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        respond(created, PaymentStatus.READY, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.FAILED, OrderStatus.FAILED, MemberCouponStatus.EXPIRED, 100);
        verify(portOnePort, never()).cancelPayment(any(), any(), any());
        tx(() -> assertThat(entityManager.find(Order.class, orderId(created)).getPayment().getFailReason())
                .isEqualTo("결제 미완료로 주문 종료"));
    }

    @Test
    @DisplayName("결제창을 열지 않아 결제사에 이력이 없는 주문도 종료하고 쿠폰을 돌려준다")
    void closesNeverAttemptedOrder() {
        var created = create(coupon.getId());
        when(portOnePort.getPaymentById(created.merchantUid())).thenThrow(new NotFoundException(ErrorCode.PAYMENT_NOT_FOUND));
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.FAILED, OrderStatus.FAILED, MemberCouponStatus.AVAILABLE, 100);
        assertThat(reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 100)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"READY", "FAILED"})
    @DisplayName("미결제 종료나 결제 실패 뒤 같은 결제 번호로 결제되면 주문을 되살리지 않고 한 번만 전액 환불한다")
    void refundsLateWebhookAfterClosing(PaymentStatus closedBy) {
        var created = create(coupon.getId());
        respond(created, closedBy, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        confirmRefundAfterPaidQuery(created);
        paymentUseCase.webhook(event(created, PaymentStatus.PAID));
        paymentUseCase.webhook(event(created, PaymentStatus.PAID));
        assertLateRefund(created, OrderStatus.REJECTED);
        verify(notificationUseCase, never()).notifyPaidOrder(any());
    }

    @Test
    @DisplayName("결제 전에 취소한 주문이 결제되면 취소 상태를 유지한 채 전액 환불하고 환불액을 기록한다")
    void refundsLatePaymentAfterCustomerCancellation() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.READY, 0);
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        confirmRefundAfterPaidQuery(created);
        paymentUseCase.webhook(event(created, PaymentStatus.PAID));
        assertLateRefund(created, OrderStatus.CANCELED);
    }

    @Test
    @DisplayName("늦은 결제의 리다이렉트는 환불 결과를 보존하고 고객에게 완료가 아님을 알린다")
    void keepsLateRefundWhenRedirectFails() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.READY, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        confirmRefundAfterPaidQuery(created);
        assertThatThrownBy(() -> paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid())))
                .isInstanceOf(LatePaymentRefundedException.class);
        assertLateRefund(created, OrderStatus.REJECTED);
    }

    @Test
    @DisplayName("성공 알림이 누락된 늦은 결제도 정해진 시간 안에는 배치가 찾아 환불하고 환불 후에는 제외한다")
    void findsLatePaymentWithoutWebhook() {
        var closed = create(null);
        var cancelled = create(coupon.getId());
        respond(closed, PaymentStatus.READY, 0);
        reconciliation.reconcile(closed.merchantUid(), PENDING_BEFORE);
        respond(cancelled, PaymentStatus.READY, 0);
        orderUseCase.cancelOrder(orderId(cancelled), customer.getId());
        moveTo(LATE_AFTER.minusSeconds(1));
        assertThat(targets()).isEmpty();
        moveTo(LATE_AFTER);
        assertThat(targets()).containsExactlyInAnyOrder(closed.merchantUid(), cancelled.merchantUid());
        confirmRefundAfterPaidQuery(closed);
        when(portOnePort.getPaymentById(cancelled.merchantUid())).thenReturn(
                response(cancelled, PaymentStatus.PAID, 0), response(cancelled, PaymentStatus.CANCELLED, 10109));
        targets().forEach(uid -> reconciliation.reconcile(uid, PENDING_BEFORE));
        assertLateRefund(cancelled, OrderStatus.CANCELED);
        verify(portOnePort, times(1)).cancelPayment(eq(closed.merchantUid()), eq(11110), any());
        moveTo(LATE_AFTER);
        assertThat(targets()).isEmpty();
    }

    @Test
    @DisplayName("늦은 결제의 환불 응답을 받지 못하면 미확정으로 남기고 다음 배치에서 확인한다")
    void retriesUnknownLateRefund() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.READY, 0);
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        respond(created, PaymentStatus.PAID, 0);
        doThrow(new IllegalStateException("응답 유실")).when(portOnePort).cancelPayment(any(), any(), any());
        assertThatThrownBy(() -> paymentUseCase.webhook(event(created, PaymentStatus.PAID)))
                .isInstanceOf(IllegalStateException.class);
        tx(() -> assertThat(entityManager.find(PaymentRefund.class, created.merchantUid()).getStatus())
                .isEqualTo(RefundStatus.UNKNOWN));
        respond(created, PaymentStatus.CANCELLED, 10109);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertLateRefund(created, OrderStatus.CANCELED);
    }

    @Test
    @DisplayName("결제사 조회에 실패하면 예약을 유지하고 다음 배치 대상으로 남긴다")
    void retainsReservationAfterQueryFailure() {
        var created = create(coupon.getId());
        when(portOnePort.getPaymentById(created.merchantUid())).thenThrow(new IllegalStateException("조회 실패"));
        assertThatThrownBy(() -> reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE))
                .isInstanceOf(IllegalStateException.class);
        assertState(created, PaymentStatus.READY, OrderStatus.PENDING, MemberCouponStatus.RESERVED, 100);
        assertThat(reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 100))
                .extracting("merchantUid").containsExactly(created.merchantUid());
    }

    @Test
    @DisplayName("실패가 확인되면 예약을 해제하고 이미 지난 쿠폰 기한은 연장하지 않는다")
    void releasesConfirmedFailureAsExpired() {
        var created = create(coupon.getId());
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        respond(created, PaymentStatus.FAILED, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.FAILED, OrderStatus.FAILED, MemberCouponStatus.EXPIRED, 100);
        tx(() -> assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getExpiresAt()).isEqualTo(EXPIRES_AT));
    }

    @Test
    @DisplayName("픽업 시간이 지난 뒤 확인한 결제 성공은 실결제액 전체 환불 후 예약을 해제한다")
    void refundsDelayedSuccessAfterPickup() {
        var created = create(coupon.getId());
        when(clock.instant()).thenReturn(ISSUED_AT.plusHours(2).toInstant(ZoneOffset.UTC));
        confirmRefundAfterPaidQuery(created);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.CANCELLED, OrderStatus.REJECTED, MemberCouponStatus.AVAILABLE, 100);
        verify(portOnePort).cancelPayment(created.merchantUid(), 10109, "결제 재확인 후 주문 취소");
        tx(() -> {
            assertThat(entityManager.find(Order.class, orderId(created)).getRejectReason()).isEqualTo(RejectReason.SYSTEM);
            assertThat(entityManager.find(PaymentRefund.class, created.merchantUid()).getRefundedAmount()).isEqualTo(10109);
        });
    }

    @Test
    @DisplayName("자정을 넘는 판매 시간이거나 판매 날짜가 달라져도 주문 생성에서 허용한 픽업 시간이면 환불하지 않는다")
    void confirmsDelayedSuccessWithSameTimeRuleAsOrderCreation() {
        var created = create(coupon.getId());
        // 판매를 켜면 시작·종료가 같은 날짜로 맞춰져 자정을 넘는 상품은 종료 일시가 시작 일시보다 앞선다.
        tx(() -> entityManager.createQuery("update Goods g set g.startTime = :start, g.endTime = :end where g.id = :id")
                .setParameter("start", ISSUED_AT.plusDays(1))
                .setParameter("end", ISSUED_AT.plusDays(1).minusHours(1))
                .setParameter("id", goods.getId()).executeUpdate());
        respond(created, PaymentStatus.PAID, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.PAID, OrderStatus.PAID, MemberCouponStatus.USED, 98);
        verify(portOnePort, never()).cancelPayment(any(), any(), any());
    }

    @Test
    @DisplayName("늦은 결제 성공에 필요한 재고가 부족하면 주문을 진행하지 않고 환불한다")
    void refundsWhenStockIsInsufficient() {
        var created = create(coupon.getId());
        tx(() -> entityManager.find(Goods.class, goods.getId()).getStock().editQuantity(1));
        confirmRefundAfterPaidQuery(created);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.CANCELLED, OrderStatus.REJECTED, MemberCouponStatus.AVAILABLE, 1);
    }

    @Test
    @DisplayName("실패한 주문의 늦은 결제를 환불해도 다른 주문에 재사용한 쿠폰은 유지한다")
    void protectsReusedCouponWhenOldPaymentSucceedsLate() {
        var old = create(coupon.getId());
        respond(old, PaymentStatus.FAILED, 0);
        paymentUseCase.webhook(event(old, PaymentStatus.FAILED));
        var next = create(coupon.getId());
        confirmRefundAfterPaidQuery(old);
        reconciliation.reconcile(old.merchantUid(), PENDING_BEFORE);
        assertState(old, PaymentStatus.CANCELLED, OrderStatus.REJECTED, MemberCouponStatus.RESERVED, 100);
        tx(() -> assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getReservedOrderId()).isEqualTo(orderId(next)));
    }

    @Test
    @DisplayName("환불 응답 유실 후 배치가 전체 취소를 확인하면 외부 환불을 반복하지 않고 복구한다")
    void recoversUnknownRefund() {
        var created = paid();
        doThrow(new IllegalStateException("응답 유실")).when(portOnePort)
                .cancelPayment(eq(created.merchantUid()), eq(10109), any());
        assertThatThrownBy(() -> orderUseCase.cancelOrder(orderId(created), customer.getId()))
                .isInstanceOf(IllegalStateException.class);
        respond(created, PaymentStatus.CANCELLED, 10109);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.CANCELLED, OrderStatus.CANCELED, MemberCouponStatus.AVAILABLE, 100);
        verify(portOnePort, times(1)).cancelPayment(eq(created.merchantUid()), eq(10109), any());
    }

    @Test
    @DisplayName("외부 환불 확인 후 내부 롤백은 보존된 확인 기록으로 복구하며 매장 거절 사유를 유지한다")
    void reappliesConfirmedRefundAfterRollback() {
        var created = paid();
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, PaymentStatus.PAID, 0), response(created, PaymentStatus.CANCELLED, 10109));
        doThrow(new IllegalStateException("알림 실패")).doNothing().when(notificationUseCase).notifyRejectOrder(any());
        assertThatThrownBy(() -> orderUseCase.rejectOrder(new RejectOrderServiceRequest(
                orderId(created), owner.getId(), RejectReason.STORE_ISSUE))).isInstanceOf(IllegalStateException.class);
        clearInvocations(portOnePort);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.CANCELLED, OrderStatus.REJECTED, MemberCouponStatus.AVAILABLE, 100);
        verify(portOnePort, never()).getPaymentById(any());
        verify(portOnePort, never()).cancelPayment(any(), any(), any());
        tx(() -> assertThat(entityManager.find(Order.class, orderId(created)).getRejectReason()).isEqualTo(RejectReason.STORE_ISSUE));
    }

    @Test
    @DisplayName("결제만 확정되고 예약이 남은 경우 재고를 재차 차감하지 않고 쿠폰 사용만 확정한다")
    void fixesPaidCouponMismatchWithoutDuplicatingStock() {
        var created = create(coupon.getId());
        tx(() -> {
            var payment = entityManager.find(Order.class, orderId(created)).getPayment();
            stockService.decreaseForPayment(payment);
            payment.paid(response(created, PaymentStatus.PAID, 0), com.magambell.server.payment.domain.enums.PaymentCompletionType.WEBHOOK);
            age(payment);
        });
        assertThat(reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 100)).hasSize(1);
        respond(created, PaymentStatus.PAID, 0);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.PAID, OrderStatus.PAID, MemberCouponStatus.USED, 98);
        verify(notificationUseCase, never()).notifyPaidOrder(any());
    }

    @Test
    @DisplayName("이미 취소된 결제에 남은 쿠폰은 외부 전체 취소 확인 후 복구한다")
    void fixesCancelledCouponMismatch() {
        var created = paid();
        tx(() -> {
            var payment = entityManager.find(Order.class, orderId(created)).getPayment();
            stockService.restoreStockIfNecessary(payment);
            payment.hookCancel();
            age(payment);
        });
        assertThat(reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 100)).hasSize(1);
        respond(created, PaymentStatus.CANCELLED, 10109);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.CANCELLED, OrderStatus.CANCELED, MemberCouponStatus.AVAILABLE, 100);
    }

    @Test
    @DisplayName("재확인 성공 처리 중 예외가 나면 전체 롤백하고 다음 재확인에서 한 번만 반영한다")
    void retriesFailedSettlementAtomically() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, 0);
        doThrow(new IllegalStateException("알림 실패")).doNothing().when(notificationUseCase).notifyPaidOrder(any());
        assertThatThrownBy(() -> reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE))
                .isInstanceOf(IllegalStateException.class);
        assertState(created, PaymentStatus.READY, OrderStatus.PENDING, MemberCouponStatus.RESERVED, 100);
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        assertState(created, PaymentStatus.PAID, OrderStatus.PAID, MemberCouponStatus.USED, 98);
    }

    @Test
    @DisplayName("최근 결제는 오래된 대상 목록에 있더라도 잠금 획득 후 다시 확인해 건너뛴다")
    void skipsFreshPayment() {
        var created = create(coupon.getId());
        tx(() -> entityManager.createQuery("update Payment p set p.createdAt = :now where p.merchantUid = :uid")
                .setParameter("now", NOW).setParameter("uid", created.merchantUid()).executeUpdate());
        reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
        verify(portOnePort, never()).getPaymentById(any());
        assertState(created, PaymentStatus.READY, OrderStatus.PENDING, MemberCouponStatus.RESERVED, 100);
    }

    @Test
    @DisplayName("금액이 다른 결제 조회 결과는 반영하거나 임의로 환불하지 않는다")
    void refusesMismatchedAmount() {
        var created = create(coupon.getId());
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(new PortOnePaymentResponse(
                created.merchantUid(), "transaction", "store", PaymentStatus.PAID, OffsetDateTime.now(),
                new PortOnePaymentResponse.Method("card", null, null), new PortOnePaymentResponse.Amount(11110, 0)));
        assertThatThrownBy(() -> reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE))
                .isInstanceOf(InvalidRequestException.class);
        assertState(created, PaymentStatus.READY, OrderStatus.PENDING, MemberCouponStatus.RESERVED, 100);
        verify(portOnePort, never()).cancelPayment(any(), any(), any());
    }

    @Test
    @DisplayName("종료하거나 조회에 실패한 첫 페이지가 남아 있어도 다음 페이지의 결제를 처리한다")
    void scansPastUnresolvedEarlierPayments() {
        var waiting = create(coupon.getId());
        var failed = create(null);
        var success = create(null);
        respond(waiting, PaymentStatus.READY, 0);
        when(portOnePort.getPaymentById(failed.merchantUid())).thenThrow(new IllegalStateException("조회 실패"));
        respond(success, PaymentStatus.PAID, 0);
        var scheduler = new PaymentReconciliationScheduler(reconciliationQuery, reconciliation, clock, 30, 5, 120, 1);
        scheduler.reconcilePayments();
        tx(() -> {
            assertThat(entityManager.find(Order.class, orderId(waiting)).getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
            assertThat(entityManager.find(Order.class, orderId(failed)).getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.READY);
            assertThat(entityManager.find(Order.class, orderId(success)).getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(98);
        });
        verify(portOnePort, times(1)).getPaymentById(waiting.merchantUid());
    }

    @Test
    @DisplayName("배치와 성공 웹훅이 동시에 처리돼도 쿠폰과 재고를 한 번만 반영한다")
    void reconcilesConcurrentlyWithWebhook() throws Exception {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, 0);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var batch = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                reconciliation.reconcile(created.merchantUid(), PENDING_BEFORE);
                return true;
            });
            var callback = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                paymentUseCase.webhook(event(created, PaymentStatus.PAID));
                return true;
            });
            start.countDown();
            batch.get(15, TimeUnit.SECONDS);
            callback.get(15, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertState(created, PaymentStatus.PAID, OrderStatus.PAID, MemberCouponStatus.USED, 98);
        verify(notificationUseCase, times(1)).notifyPaidOrder(any());
    }

    @Test
    @DisplayName("신규 대기 결제와 정상 결제는 제외하고 오래된 환불 기록은 포함한다")
    void selectsOnlyEligibleCandidates() {
        var old = create(coupon.getId());
        var fresh = create(null);
        var normal = create(null);
        var refund = create(null);
        respond(normal, PaymentStatus.PAID, 0);
        paymentUseCase.webhook(event(normal, PaymentStatus.PAID));
        tx(() -> {
            entityManager.createQuery("update Payment p set p.createdAt = :now, p.modifiedAt = :now where p.merchantUid <> :old")
                    .setParameter("now", NOW).setParameter("old", old.merchantUid()).executeUpdate();
            var pendingRefund = PaymentRefund.request(refund.merchantUid(), refund.totalAmount(), "고객님 주문 취소", null);
            entityManager.persist(pendingRefund);
            entityManager.flush();
            entityManager.createQuery("update PaymentRefund r set r.modifiedAt = :old where r.merchantUid = :uid")
                    .setParameter("old", OLD).setParameter("uid", refund.merchantUid()).executeUpdate();
        });
        var firstPage = reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 1);
        assertThat(firstPage).extracting("merchantUid").containsExactly(old.merchantUid());
        assertThat(reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, firstPage.getFirst().paymentId(), 100))
                .extracting("merchantUid").containsExactly(refund.merchantUid());
    }

    private CreateOrderResponseDTO create(Long couponId) {
        var result = orderUseCase.createOrder(new CreateOrderServiceRequest(goods.getId(), 2, 11110,
                ISSUED_AT.plusHours(1), null, couponId), customer.getId(), ISSUED_AT);
        tx(() -> age(entityManager.find(Order.class, orderId(result)).getPayment()));
        return result;
    }

    private CreateOrderResponseDTO paid() {
        var result = create(coupon.getId());
        respond(result, PaymentStatus.PAID, 0);
        paymentUseCase.webhook(event(result, PaymentStatus.PAID));
        return result;
    }

    private void age(Payment payment) {
        entityManager.flush();
        entityManager.createQuery("update Payment p set p.createdAt = :old, p.modifiedAt = :old where p.id = :id")
                .setParameter("old", OLD).setParameter("id", payment.getId()).executeUpdate();
    }

    private void assertState(CreateOrderResponseDTO created, PaymentStatus paymentStatus, OrderStatus orderStatus,
                             MemberCouponStatus couponStatus, int stockQuantity) {
        tx(() -> {
            var order = entityManager.find(Order.class, orderId(created));
            assertThat(order.getPayment().getPaymentStatus()).isEqualTo(paymentStatus);
            assertThat(order.getOrderStatus()).isEqualTo(orderStatus);
            assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getStatus()).isEqualTo(couponStatus);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(stockQuantity);
        });
    }

    private void confirmRefundAfterPaidQuery(CreateOrderResponseDTO created) {
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.PAID, 0),
                response(created, PaymentStatus.PAID, 0), response(created, PaymentStatus.CANCELLED, created.totalAmount()));
    }

    private void assertLateRefund(CreateOrderResponseDTO created, OrderStatus orderStatus) {
        assertState(created, PaymentStatus.CANCELLED, orderStatus, MemberCouponStatus.AVAILABLE, 100);
        verify(portOnePort, times(1)).cancelPayment(eq(created.merchantUid()), eq(10109), any());
        tx(() -> {
            var refund = entityManager.find(PaymentRefund.class, created.merchantUid());
            assertThat(refund.getStatus()).isEqualTo(RefundStatus.CONFIRMED);
            assertThat(refund.getRefundedAmount()).isEqualTo(10109);
        });
    }

    private void moveTo(LocalDateTime createdAt) {
        tx(() -> {
            entityManager.createQuery("update Payment p set p.createdAt = :created, p.modifiedAt = :old")
                    .setParameter("created", createdAt).setParameter("old", OLD).executeUpdate();
        });
    }

    private List<String> targets() {
        return reconciliationQuery.findTargets(PENDING_BEFORE, RETRY_BEFORE, LATE_AFTER, null, 100).stream()
                .map(target -> target.merchantUid()).toList();
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private Long orderId(CreateOrderResponseDTO created) {
        return Long.valueOf(created.merchantUid().substring("ORDER_".length()));
    }

    private PortOnePaymentResponse response(CreateOrderResponseDTO created, PaymentStatus status, int refunded) {
        return new PortOnePaymentResponse(created.merchantUid(), "transaction", "store", status, OffsetDateTime.now(),
                new PortOnePaymentResponse.Method("card", null, null), new PortOnePaymentResponse.Amount(created.totalAmount(), refunded));
    }

    private void respond(CreateOrderResponseDTO created, PaymentStatus status, int refunded) {
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, status, refunded));
    }

    private PortOneWebhookServiceRequest event(CreateOrderResponseDTO created, PaymentStatus status) {
        return new PortOneWebhookServiceRequest(status, null, null, created.merchantUid(), null, null);
    }
}
