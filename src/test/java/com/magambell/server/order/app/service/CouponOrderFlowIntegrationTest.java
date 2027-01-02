package com.magambell.server.order.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.adapter.out.persistence.CouponOrderQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponReservationQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponIssueUseCase;
import com.magambell.server.coupon.app.port.in.CouponOrderQueryUseCase;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.in.request.IssueCouponServiceRequest;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.app.service.CouponCancellationService;
import com.magambell.server.coupon.app.service.CouponIssueService;
import com.magambell.server.coupon.app.service.CouponOrderQueryService;
import com.magambell.server.coupon.app.service.CouponPaymentService;
import com.magambell.server.coupon.app.service.CouponPolicyService;
import com.magambell.server.coupon.app.service.CouponQueryService;
import com.magambell.server.coupon.app.service.CouponReservationService;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.goods.adapter.out.persistence.GoodsQueryAdapter;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.goods.domain.enums.SaleStatus;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.adapter.out.persistence.OrderCommandAdapter;
import com.magambell.server.order.adapter.out.persistence.OrderQueryAdapter;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import com.magambell.server.order.app.port.in.request.CustomerOrderListServiceRequest;
import com.magambell.server.order.app.port.in.request.OwnerOrderListServiceRequest;
import com.magambell.server.order.app.port.out.response.CreateOrderResponseDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreSalesSummaryDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.enums.OrderRefundStatus;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.adapter.out.persistence.PaymentCommandAdapter;
import com.magambell.server.payment.adapter.out.persistence.PaymentQueryAdapter;
import com.magambell.server.payment.adapter.out.persistence.PaymentReconciliationQueryAdapter;
import com.magambell.server.payment.adapter.out.persistence.PaymentRefundJournalAdapter;
import com.magambell.server.payment.app.port.in.PaymentReconciliationUseCase;
import com.magambell.server.payment.app.port.in.PaymentUseCase;
import com.magambell.server.payment.app.port.in.request.PortOneWebhookServiceRequest;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.app.port.out.response.SalesAmountDetailDTO;
import com.magambell.server.payment.app.service.PaymentReconciliationService;
import com.magambell.server.payment.app.service.PaymentRefundService;
import com.magambell.server.payment.app.service.PaymentService;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import com.magambell.server.rewardcode.app.port.in.RewardRevocationUseCase;
import com.magambell.server.stock.adapter.out.persistence.StockCommandAdapter;
import com.magambell.server.stock.adapter.out.persistence.StockQueryAdapter;
import com.magambell.server.stock.app.service.StockService;
import com.magambell.server.store.adapter.out.persistence.StoreQueryAdapter;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 쿠폰 발급부터 주문·결제·환불·조회까지 실제 서비스와 조회 쿼리를 연결해 검증한다. 결제사와 알림만 대체한다. */
@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponPolicyService.class, CouponIssueService.class,
        CouponQueryService.class, CouponOrderQueryService.class, CouponReservationService.class, CouponPaymentService.class,
        CouponCancellationService.class, CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class, CouponOrderQueryAdapter.class,
        CouponReservationQueryAdapter.class, OrderService.class, OrderCancellationService.class, OrderCommandAdapter.class,
        OrderQueryAdapter.class, PaymentService.class, PaymentRefundService.class, PaymentReconciliationService.class,
        PaymentCommandAdapter.class, PaymentQueryAdapter.class, PaymentRefundJournalAdapter.class,
        PaymentReconciliationQueryAdapter.class, StockService.class, StockCommandAdapter.class, StockQueryAdapter.class,
        StoreQueryAdapter.class, UserQueryAdapter.class, GoodsQueryAdapter.class,
        CouponOrderFlowIntegrationTest.FakePortOne.class})
class CouponOrderFlowIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private CouponPolicyUseCase couponPolicyUseCase;
    @Autowired private CouponIssueUseCase couponIssueUseCase;
    @Autowired private CouponQueryUseCase couponQueryUseCase;
    @Autowired private CouponOrderQueryUseCase couponOrderQueryUseCase;
    @Autowired private OrderUseCase orderUseCase;
    @Autowired private PaymentUseCase paymentUseCase;
    @Autowired private PaymentReconciliationUseCase reconciliation;
    @Autowired private FakePortOne portOne;
    @MockBean private RewardRevocationUseCase rewardRevocationUseCase;
    @MockBean private NotificationUseCase notificationUseCase;
    @MockBean(name = "couponClock") private Clock clock;

    private User customer;
    private User owner;
    private Goods goods;
    private Long couponId;

    @BeforeEach
    void setUp() {
        moveClock(ISSUED_AT);
        portOne.reset();
        tx(() -> {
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
        });
        var policy = couponPolicyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(
                CouponIssuanceMode.SINGLE_PER_MEMBER, terms().discountValue(1001).costBearer(CouponCostBearer.SHARED)
                .platformSharePercent(70).storeSharePercent(30).build()));
        couponId = couponIssueUseCase.issueCoupon(new IssueCouponServiceRequest(customer.getId(), policy.policyId(),
                CouponIssueSource.MANUAL, "flow")).memberCouponId();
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
    @DisplayName("발급한 쿠폰의 예상 금액이 주문·결제·조회·매출·환불까지 같은 금액으로 이어진다")
    void keepsAmountsConsistentThroughWholeFlow() {
        var quote = couponOrderQueryUseCase.getQuote(
                new CouponQuoteServiceRequest(goods.getId(), 2, couponId), customer.getId());
        var created = create(couponId);
        assertThat(created.totalAmount()).isEqualTo(quote.amounts().paymentAmount()).isEqualTo(10109);
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.RESERVED);

        portOne.pay(created);
        webhook(created, PaymentStatus.PAID);

        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.USED);
        assertThat(stock()).isEqualTo(98);
        assertThat(customerOrders()).singleElement().satisfies(order -> {
            assertThat(order.totalPrice()).isEqualTo(11110);
            assertThat(order.couponDiscountAmount()).isEqualTo(1001);
            assertThat(order.paymentAmount()).isEqualTo(10109);
        });
        assertThat(ownerOrders())
                .singleElement().satisfies(order -> {
                    assertThat(order.platformDiscountAmount()).isEqualTo(701);
                    assertThat(order.storeDiscountAmount()).isEqualTo(300);
                });
        assertThat(sales().totalAmount()).isEqualTo(10109);
        assertThat(sales().totalDetail()).isEqualTo(new SalesAmountDetailDTO(11110L, 1001L, 701L, 300L));

        orderUseCase.cancelOrder(orderId(created), customer.getId());

        assertThat(portOne.refunds).containsExactly(Map.entry(created.merchantUid(), 10109));
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(stock()).isEqualTo(100);
        var detail = orderUseCase.getOrderDetail(orderId(created), customer.getId()).toResponse();
        assertThat(detail.orderStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(detail.refundStatus()).isEqualTo(OrderRefundStatus.COMPLETED);
        assertThat(detail.refundAmount()).isEqualTo(10109);
        assertThat(sales().totalAmount()).isZero();
        assertThat(sales().totalDetail()).isEqualTo(SalesAmountDetailDTO.EMPTY);
    }

    @Test
    @DisplayName("만료일 23:59까지 주문할 수 있고 자정부터 거부하며, 자정 전 예약은 이후 결제돼도 사용되고 환불 시 연장되지 않는다")
    void enforcesExpiryBoundary() {
        moveClock(EXPIRES_AT);
        assertThatThrownBy(() -> create(couponId)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.COUPON_NOT_AVAILABLE.name());
        assertThat(count("Order")).isZero();

        moveClock(EXPIRES_AT.minusSeconds(1));
        var created = create(couponId);
        moveClock(EXPIRES_AT.plusMinutes(1));
        portOne.pay(created);
        webhook(created, PaymentStatus.PAID);
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.USED);

        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.EXPIRED);
        assertThat(portOne.refunds).hasSize(1);
    }

    @Test
    @DisplayName("실패한 주문의 늦은 성공이 반복 도착해도 한 번만 환불하고, 같은 쿠폰을 쓴 새 주문은 영향을 받지 않는다")
    void isolatesLateAndDuplicateResultsFromNewOrder() {
        var failed = create(couponId);
        portOne.set(failed, PaymentStatus.FAILED);
        webhook(failed, PaymentStatus.FAILED);
        webhook(failed, PaymentStatus.FAILED);
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);

        var next = create(couponId);
        portOne.pay(next);
        webhook(next, PaymentStatus.PAID);
        portOne.pay(failed);
        webhook(failed, PaymentStatus.PAID);
        assertThat(portOne.status(failed)).isEqualTo(PaymentStatus.CANCELLED);
        webhook(failed, PaymentStatus.CANCELLED);
        webhook(next, PaymentStatus.PAID);

        assertThat(portOne.refunds).containsExactly(Map.entry(failed.merchantUid(), 10109));
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.USED);
        assertThat(stock()).isEqualTo(98);
        assertThat(sales().totalOrderCount()).isEqualTo(1);
        verify(notificationUseCase, times(1)).notifyPaidOrder(any());
    }

    @Test
    @DisplayName("결제하지 않고 이탈한 주문은 배치가 종료해 쿠폰을 돌려주고 목록에 노출하지 않는다")
    void returnsCouponOfAbandonedOrder() {
        var abandoned = create(couponId);
        reconcile(abandoned);

        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(customerOrders()).isEmpty();
        assertThat(create(couponId).totalAmount()).isEqualTo(10109);
    }

    @Test
    @DisplayName("결제창을 닫고 취소하면 쿠폰을 바로 다시 쓸 수 있고 목록에서 제외하며, 늦게 결제되면 환불 내역과 함께 노출한다")
    void hidesUnpaidCancellationUntilLatePaymentIsRefunded() {
        var canceled = create(couponId);
        orderUseCase.cancelOrder(orderId(canceled), customer.getId());

        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(customerOrders()).isEmpty();
        assertThat(ownerOrders()).isEmpty();
        assertThat(create(couponId).totalAmount()).isEqualTo(10109);

        portOne.pay(canceled);
        webhook(canceled, PaymentStatus.PAID);

        assertThat(portOne.refunds).containsExactly(Map.entry(canceled.merchantUid(), 10109));
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(customerOrders()).extracting(OrderListDTO::orderId).containsExactly(orderId(canceled));
        assertThat(ownerOrders()).extracting(OrderStoreListDTO::orderId).containsExactly(orderId(canceled));
    }

    @RepeatedTest(3)
    @DisplayName("고객 취소와 결제 성공이 동시에 도착해도 결제액은 한 번만 환불되고 쿠폰과 재고가 복구된다")
    void settlesConcurrentCancellationAndPayment() throws Exception {
        var created = create(couponId);
        portOne.pay(created);

        runTogether(() -> orderUseCase.cancelOrder(orderId(created), customer.getId()),
                () -> webhook(created, PaymentStatus.PAID));

        assertThat(portOne.refunds).containsExactly(Map.entry(created.merchantUid(), 10109));
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(stock()).isEqualTo(100);
        assertThat(orderUseCase.getOrderDetail(orderId(created), customer.getId()).orderStatus())
                .isEqualTo(OrderStatus.CANCELED);
    }

    @RepeatedTest(3)
    @DisplayName("같은 쿠폰의 동시 주문은 하나만 성공한다")
    void allowsOnlyOneConcurrentOrderPerCoupon() throws Exception {
        assertThatThrownBy(() -> runTogether(() -> create(couponId), () -> create(couponId)))
                .hasRootCauseInstanceOf(InvalidRequestException.class);
        assertThat(count("Order")).isEqualTo(1);
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.RESERVED);
    }

    @Test
    @DisplayName("쿠폰 도입 전에 생성된 주문도 조회·매출·환불을 기존 주문 금액으로 처리한다")
    void supportsOrdersCreatedBeforeCoupon() {
        var legacy = create(null);
        tx(() -> entityManager.createQuery("update Order o set o.paymentAmount = null").executeUpdate());
        portOne.pay(legacy);
        webhook(legacy, PaymentStatus.PAID);

        assertThat(customerOrders()).singleElement().satisfies(order -> {
            assertThat(order.paymentAmount()).isEqualTo(11110);
            assertThat(order.couponDiscountAmount()).isZero();
        });
        assertThat(sales().totalAmount()).isEqualTo(11110);
        assertThat(sales().totalDetail()).isEqualTo(new SalesAmountDetailDTO(11110L, 0L, 0L, 0L));
        orderUseCase.cancelOrder(orderId(legacy), customer.getId());
        assertThat(portOne.refunds).containsExactly(Map.entry(legacy.merchantUid(), 11110));
        assertThat(couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
    }

    private CreateOrderResponseDTO create(Long memberCouponId) {
        return orderUseCase.createOrder(new CreateOrderServiceRequest(goods.getId(), 2, 11110,
                EXPIRES_AT.plusDays(1).toLocalDate().atTime(4, 0), null, memberCouponId), customer.getId(), ISSUED_AT);
    }

    private void webhook(CreateOrderResponseDTO created, PaymentStatus status) {
        paymentUseCase.webhook(new PortOneWebhookServiceRequest(status, null, null, created.merchantUid(), null, null));
    }

    private void reconcile(CreateOrderResponseDTO created) {
        reconciliation.reconcile(created.merchantUid(), LocalDateTime.now().plusMinutes(1));
    }

    private List<OrderStoreListDTO> ownerOrders() {
        return orderUseCase.getOrderStoreList(new OwnerOrderListServiceRequest(1, 10, null), owner.getId());
    }

    private List<OrderListDTO> customerOrders() {
        return orderUseCase.getOrderList(new CustomerOrderListServiceRequest(1, 10), customer.getId());
    }

    private OrderStoreSalesSummaryDTO sales() {
        return orderUseCase.getStoreSalesSummary(owner.getId(), LocalDateTime.now().plusDays(1));
    }

    private MemberCouponStatus couponStatus() {
        var coupons = couponQueryUseCase.getMemberCoupons(new MemberCouponListServiceRequest(1, 10, null), customer.getId());
        assertThat(coupons.coupons()).hasSize(1);
        return coupons.coupons().getFirst().status();
    }

    private int stock() {
        return new TransactionTemplate(transactionManager).execute(status ->
                entityManager.find(Goods.class, goods.getId()).getStockQuantity());
    }

    private long count(String entity) {
        return entityManager.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult();
    }

    private Long orderId(CreateOrderResponseDTO created) {
        return Long.valueOf(created.merchantUid().substring("ORDER_".length()));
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
            Exception failure = null;
            for (var future : futures) {
                try {
                    future.get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    failure = e;
                }
            }
            if (failure != null) {
                throw failure;
            }
        }
    }

    /** 결제 번호별 상태를 기억하는 결제사 대역. 결제를 시도하지 않은 번호는 실제와 같이 조회되지 않는다. */
    static class FakePortOne implements PortOnePort {
        private final Map<String, PortOnePaymentResponse> payments = new ConcurrentHashMap<>();
        private final Map<String, Integer> refunds = new ConcurrentHashMap<>();

        void reset() {
            payments.clear();
            refunds.clear();
        }

        void pay(CreateOrderResponseDTO order) {
            set(order, PaymentStatus.PAID);
        }

        void set(CreateOrderResponseDTO order, PaymentStatus status) {
            put(order.merchantUid(), order.totalAmount(), status, 0);
        }

        PaymentStatus status(CreateOrderResponseDTO order) {
            return payments.get(order.merchantUid()).status();
        }

        private void put(String id, int amount, PaymentStatus status, int cancelled) {
            payments.put(id, new PortOnePaymentResponse(id, "transaction-" + id, "store", status, OffsetDateTime.now(),
                    new PortOnePaymentResponse.Method("card", null, null), new PortOnePaymentResponse.Amount(amount, cancelled)));
        }

        @Override
        public PortOnePaymentResponse getPaymentById(String paymentId) {
            var payment = payments.get(paymentId);
            if (payment == null) {
                throw new NotFoundException(ErrorCode.PAYMENT_NOT_FOUND);
            }
            return payment;
        }

        @Override
        public void cancelPayment(String paymentId, Integer totalPrice, String reason) {
            // 이미 취소한 결제의 재취소는 실제 결제사처럼 거부해 중복 환불 시도를 드러낸다.
            if (payments.get(paymentId).status() != PaymentStatus.PAID) {
                throw new IllegalStateException("이미 취소된 결제");
            }
            refunds.merge(paymentId, totalPrice, Integer::sum);
            put(paymentId, totalPrice, PaymentStatus.CANCELLED, totalPrice);
        }
    }
}
