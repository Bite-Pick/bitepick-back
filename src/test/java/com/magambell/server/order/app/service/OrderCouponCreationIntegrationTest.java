package com.magambell.server.order.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.magambell.server.common.exception.InternalServerException;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.adapter.out.persistence.CouponReservationQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.app.port.in.CouponReservationUseCase;
import com.magambell.server.coupon.app.service.CouponReservationService;
import com.magambell.server.coupon.app.service.CouponPaymentService;
import com.magambell.server.payment.app.service.PaymentService;
import com.magambell.server.payment.app.service.PaymentRefundService;
import com.magambell.server.payment.adapter.out.persistence.PaymentRefundJournalAdapter;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.payment.domain.enums.RefundStatus;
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
import com.magambell.server.payment.app.port.in.PaymentCompleteUseCase;
import com.magambell.server.payment.app.port.in.request.PaymentRedirectPaidServiceRequest;
import com.magambell.server.payment.app.port.in.request.PortOneWebhookServiceRequest;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import java.time.OffsetDateTime;
import static org.mockito.Mockito.doThrow;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.goods.adapter.out.persistence.GoodsQueryAdapter;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.adapter.out.persistence.OrderCommandAdapter;
import com.magambell.server.order.adapter.out.persistence.OrderQueryAdapter;
import com.magambell.server.order.domain.repository.OrderRepository;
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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, OrderService.class, OrderCommandAdapter.class,
        PaymentCommandAdapter.class, CouponReservationService.class, CouponReservationQueryAdapter.class,
        MemberCouponCommandAdapter.class, GoodsQueryAdapter.class, UserQueryAdapter.class,
        PaymentService.class, PaymentCompleteService.class, PaymentQueryAdapter.class, CouponPaymentService.class,
        OrderCancellationService.class, PaymentRefundService.class, PaymentRefundJournalAdapter.class,
        CouponCancellationService.class, StockService.class, StockCommandAdapter.class, StockQueryAdapter.class})
class OrderCouponCreationIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private OrderUseCase orderUseCase;
    @Autowired private CouponReservationUseCase couponReservationUseCase;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PaymentUseCase paymentUseCase;
    @Autowired private PaymentCompleteUseCase paymentCompleteUseCase;
    @SpyBean private PaymentCommandAdapter paymentCommandAdapter;
    @MockBean private RewardRevocationUseCase rewardRevocationUseCase;
    @MockBean private OrderQueryPort orderQueryPort;
    @Autowired private OrderRepository orderRepository;
    @SpyBean private StockService stockService;
    @MockBean private StoreQueryPort storeQueryPort;
    @MockBean private PortOnePort portOnePort;
    @MockBean private NotificationUseCase notificationUseCase;
    @MockBean(name = "couponClock") private Clock clock;

    private User customer;
    private User owner;
    private Goods goods;
    private MemberCoupon coupon;
    private boolean committedFixtures;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(ISSUED_AT.toInstant(ZoneOffset.UTC));
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            createFixtures();
        } else {
            committedFixtures = true;
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> createFixtures());
        }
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
        if (committedFixtures) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                for (String name : List.of("PaymentRefund", "CouponHistory", "Payment", "OrderGoods", "Order", "MemberCoupon",
                        "CouponPolicyVersion", "CouponPolicy", "StockHistory", "Stock", "Goods", "Store", "User")) {
                    entityManager.createQuery("delete from " + name).executeUpdate();
                }
            });
        }
    }

    @Test
    @DisplayName("쿠폰 주문은 할인 전 금액을 유지하고 할인·결제·부담액과 예약 이력을 원자적으로 저장한다")
    void createsDiscountedOrderAndReservesCoupon() {
        CreateOrderResponseDTO response = create(coupon.getId());
        entityManager.flush();
        entityManager.clear();
        Order order = onlyOrder();
        MemberCoupon reserved = entityManager.find(MemberCoupon.class, coupon.getId());
        assertThat(order.getTotalPrice()).isEqualTo(11110);
        assertThat(order.getCouponDiscountAmount()).isEqualTo(1001);
        assertThat(order.getPaymentAmount()).isEqualTo(10109);
        assertThat(order.getPlatformDiscountAmount()).isEqualTo(701);
        assertThat(order.getStoreDiscountAmount()).isEqualTo(300);
        assertThat(order.getMemberCoupon().getId()).isEqualTo(coupon.getId());
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.READY);
        assertThat(order.getPayment().getAmount()).isEqualTo(10109);
        assertThat(response.totalAmount()).isEqualTo(10109);
        assertThat(response.merchantUid()).isEqualTo("ORDER_" + order.getId());
        assertThat(reserved.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(reserved.getReservedOrderId()).isEqualTo(order.getId());
        assertThat(reserved.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.RESERVED)
                .singleElement().satisfies(history -> {
                    assertThat(history.getOrderId()).isEqualTo(order.getId());
                    assertThat(history.getPreviousStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
                    assertThat(history.getNextStatus()).isEqualTo(MemberCouponStatus.RESERVED);
                    assertThat(history.getOccurredAt()).isEqualTo(ISSUED_AT);
                });
        assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(100);
    }

    @Test
    @DisplayName("기존 5개 인자 요청과 쿠폰 미사용 주문의 금액·재고 처리를 유지한다")
    void preservesLegacyRequestAndUndiscountedOrder() {
        var request = new CreateOrderServiceRequest(goods.getId(), 2, 11110, ISSUED_AT.plusHours(1), "메모");
        var response = orderUseCase.createOrder(request, customer.getId(), ISSUED_AT);
        Order order = onlyOrder();
        assertThat(response.totalAmount()).isEqualTo(11110);
        assertThat(order.getTotalPrice()).isEqualTo(11110);
        assertThat(order.getPaymentAmount()).isEqualTo(11110);
        assertThat(order.getCouponDiscountAmount()).isZero();
        assertThat(order.getPlatformDiscountAmount()).isZero();
        assertThat(order.getStoreDiscountAmount()).isZero();
        assertThat(order.getMemberCoupon()).isNull();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
    }

    @Test
    @DisplayName("새 결제액 컬럼이 null인 기존 주문은 기존 totalPrice로 해석한다")
    void readsLegacyNullPaymentAmount() {
        create(null);
        Long orderId = onlyOrder().getId();
        entityManager.createNativeQuery("update orders set payment_amount = null where order_id = :id")
                .setParameter("id", orderId).executeUpdate();
        entityManager.clear();
        assertThat(entityManager.find(Order.class, orderId).getPaymentAmount()).isEqualTo(11110);
    }

    @Test
    @DisplayName("할인 후 금액을 totalPrice로 보내면 주문을 생성하거나 쿠폰을 예약하지 않는다")
    void rejectsClientDiscountedSubtotal() {
        assertThatThrownBy(() -> orderUseCase.createOrder(new CreateOrderServiceRequest(
                goods.getId(), 2, 10109, ISSUED_AT.plusHours(1), null, coupon.getId()), customer.getId(), ISSUED_AT))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("INVALID_TOTAL_PRICE");
        assertThat(count("Order")).isZero();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(value = MemberCouponStatus.class, names = {"RESERVED", "USED", "EXPIRED"})
    @DisplayName("이미 예약·사용·만료 처리된 쿠폰의 주문은 거부한다")
    void rejectsUnavailableCoupon(MemberCouponStatus status) {
        ReflectionTestUtils.setField(coupon, "status", status);
        assertThatThrownBy(() -> create(coupon.getId())).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_AVAILABLE");
    }

    @Test
    @DisplayName("요청 시작 시각이 오래됐어도 잠금 획득 후 현재 시각으로 만료를 재검증한다")
    void rechecksExpiryWithCurrentClock() {
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        assertThatThrownBy(() -> create(coupon.getId())).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_AVAILABLE");
        assertThat(coupon.getReservedOrderId()).isNull();
    }

    @Test
    @DisplayName("타인의 쿠폰과 존재하지 않는 쿠폰을 동일한 오류로 거부한다")
    void rejectsForeignOrMissingCoupon() {
        User other = customer("other");
        entityManager.persist(other);
        assertThatThrownBy(() -> orderUseCase.createOrder(request(coupon.getId()), other.getId(), ISSUED_AT))
                .isInstanceOf(NotFoundException.class).extracting("errorCode").isEqualTo("MEMBER_COUPON_NOT_FOUND");
        assertThatThrownBy(() -> create(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class)
                .extracting("errorCode").isEqualTo("MEMBER_COUPON_NOT_FOUND");
    }

    @Test
    @DisplayName("사장님 계정은 쿠폰을 사용해 주문할 수 없다")
    void rejectsOwnerCouponUse() {
        assertThatThrownBy(() -> orderUseCase.createOrder(request(coupon.getId()), owner.getId(), ISSUED_AT))
                .isInstanceOf(UnauthorizedException.class).extracting("errorCode")
                .isEqualTo("COUPON_RESERVATION_CUSTOMER_ONLY");
    }

    @Test
    @DisplayName("조회 이후 상품 가격이 바뀌면 기존 금액 요청을 거부한다")
    void rechecksCurrentGoodsPrice() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 10000, 40, 6000, null, goods.getSaleStatus());
        assertThatThrownBy(() -> create(coupon.getId())).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("INVALID_TOTAL_PRICE");
    }

    @Test
    @DisplayName("발급 정책이 변경·중단돼도 보유 쿠폰의 조건과 비용 부담 비율을 확정한다")
    void freezesIssuedPolicyTerms() {
        entityManager.persist(coupon.getPolicy().createVersion(terms().discountValue(500).build()));
        coupon.getPolicy().stopIssuance();
        create(coupon.getId());
        assertThat(onlyOrder().getCouponDiscountAmount()).isEqualTo(1001);
        assertThat(onlyOrder().getPlatformDiscountAmount()).isEqualTo(701);
        assertThat(onlyOrder().getStoreDiscountAmount()).isEqualTo(300);
    }

    @Test
    @DisplayName("정률 반올림과 실제 할인액 기준 분담 결과를 주문에 저장한다")
    void freezesRoundedPercentageAndCostSplit() {
        var policy = CouponPolicy.create(CouponIssuanceMode.REPEATABLE);
        entityManager.persist(policy);
        var version = policy.createVersion(terms().discountType(CouponDiscountType.PERCENTAGE).discountValue(15)
                .maximumDiscountAmount(5000).costBearer(CouponCostBearer.SHARED)
                .platformSharePercent(70).storeSharePercent(30).build());
        entityManager.persist(version);
        var percentage = MemberCoupon.create(customer, version, CouponIssueSource.MANUAL, "percentage", ISSUED_AT, EXPIRES_AT);
        entityManager.persist(percentage);
        create(percentage.getId());
        Order order = onlyOrder();
        assertThat(order.getCouponDiscountAmount()).isEqualTo(1667);
        assertThat(order.getPaymentAmount()).isEqualTo(9443);
        assertThat(order.getStoreDiscountAmount()).isEqualTo(500);
        assertThat(order.getPlatformDiscountAmount()).isEqualTo(1167);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("예약 이후 결제 데이터 저장이 실패하면 주문·결제·예약·이력을 모두 롤백한다")
    void rollsBackReservationWhenPaymentPersistenceFails() {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("결제 저장 실패");
        }).when(paymentCommandAdapter).createReadyPayment(any());
        assertThatThrownBy(() -> create(coupon.getId())).isInstanceOf(IllegalStateException.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(count("Order")).isZero();
            assertThat(count("OrderGoods")).isZero();
            assertThat(count("Payment")).isZero();
            MemberCoupon restored = entityManager.find(MemberCoupon.class, coupon.getId());
            assertThat(restored.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
            assertThat(restored.getReservedOrderId()).isNull();
            assertThat(restored.getHistories()).hasSize(1);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(100);
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("같은 쿠폰으로 동시에 주문해도 하나의 주문만 예약·생성되고 패배 요청은 롤백된다")
    void reservesCouponForOnlyOneConcurrentOrder() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Object> task = () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("동시 주문 시작 시간 초과");
            }
            try {
                return create(coupon.getId());
            } catch (CustomException e) {
                return e.getErrorCode();
            }
        };
        try {
            var first = executor.submit(task);
            var second = executor.submit(task);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Object> results = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertThat(results.stream().filter(CreateOrderResponseDTO.class::isInstance)).hasSize(1);
            assertThat(results).contains("COUPON_NOT_AVAILABLE");
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                assertThat(count("Order")).isEqualTo(1);
                assertThat(count("Payment")).isEqualTo(1);
                MemberCoupon reserved = entityManager.find(MemberCoupon.class, coupon.getId());
                assertThat(reserved.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
                assertThat(reserved.getReservedOrderId()).isEqualTo(onlyOrder().getId());
                assertThat(reserved.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.RESERVED).hasSize(1);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("예약 기능은 독립 트랜잭션으로 실행할 수 없다")
    void requiresCallerTransaction() {
        assertThatThrownBy(() -> couponReservationUseCase.reserveCoupon(coupon.getId(), null))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @ParameterizedTest
    @EnumSource(value = com.magambell.server.payment.domain.enums.PaymentCompletionType.class, names = {"REDIRECT", "WEBHOOK"})
    @DisplayName("성공 경로가 교차·중복 도착해도 쿠폰 사용과 재고 차감은 한 번만 반영한다")
    void confirmsPaymentOnce(com.magambell.server.payment.domain.enums.PaymentCompletionType first) {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, created.totalAmount());
        if (first == com.magambell.server.payment.domain.enums.PaymentCompletionType.REDIRECT) {
            paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
        } else {
            paymentUseCase.webhook(event(created, PaymentStatus.PAID));
        }
        paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
        paymentUseCase.webhook(event(created, PaymentStatus.PAID));
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.USED);
        assertThat(goods.getStockQuantity()).isEqualTo(98);
        assertThat(coupon.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.USED).hasSize(1);
    }

    @Test
    @DisplayName("중복 실패는 한 번만 해제하고 재사용된 쿠폰의 새 예약을 건드리지 않는다")
    void releasesFailureOnceAndProtectsNewReservation() {
        var first = create(coupon.getId());
        respond(first, PaymentStatus.FAILED, first.totalAmount());
        paymentUseCase.webhook(event(first, PaymentStatus.FAILED));
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(coupon.getReservedOrderId()).isNull();
        var second = create(coupon.getId());
        Long newOrderId = coupon.getReservedOrderId();
        paymentUseCase.webhook(event(first, PaymentStatus.FAILED));
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(coupon.getReservedOrderId()).isEqualTo(newOrderId);
        assertThat(coupon.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.RESERVATION_RELEASED).hasSize(1);
        respond(first, PaymentStatus.PAID, first.totalAmount());
        assertThatThrownBy(() -> paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(first.merchantUid())))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(coupon.getReservedOrderId()).isEqualTo(newOrderId);
    }

    @Test
    @DisplayName("실패 시 이미 만료됐다면 만료 상태로 해제하고 원래 기한을 유지한다")
    void releasesExpiredReservationAsExpired() {
        var created = create(coupon.getId());
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        respond(created, PaymentStatus.FAILED, created.totalAmount());
        paymentUseCase.webhook(event(created, PaymentStatus.FAILED));
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.EXPIRED);
        assertThat(coupon.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(coupon.getReservedOrderId()).isNull();
        assertThat(goods.getStockQuantity()).isEqualTo(100);
    }

    @Test
    @DisplayName("유효하게 예약된 쿠폰은 기한 이후 도착한 성공 결과에서도 사용을 확정한다")
    void confirmsHeldReservationAfterExpiry() {
        var created = create(coupon.getId());
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        respond(created, PaymentStatus.PAID, created.totalAmount());
        paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.USED);
    }

    @Test
    @DisplayName("결제 금액이 다르면 쿠폰과 결제 상태를 변경하지 않는다")
    void rejectsIncorrectPaidAmount() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, 11110);
        assertThatThrownBy(() -> paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid())))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(onlyOrder().getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.READY);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("성공 처리 도중 실패하면 결제·쿠폰·재고·이력 전체를 롤백한다")
    void rollsBackFailedSuccessProcessing() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, created.totalAmount());
        doThrow(new IllegalStateException("알림 실패")).when(notificationUseCase).notifyPaidOrder(any());
        assertThatThrownBy(() -> paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid())))
                .isInstanceOf(IllegalStateException.class);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var reloaded = entityManager.find(MemberCoupon.class, coupon.getId());
            assertThat(reloaded.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
            assertThat(reloaded.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.USED).isEmpty();
            assertThat(onlyOrder().getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.READY);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(100);
        });
    }

    @Test
    @DisplayName("테스트용 결제 완료 경로도 쿠폰과 결제 상태를 한 번만 확정한다")
    void confirmsTestPaymentOnce() {
        var created = create(coupon.getId());
        paymentCompleteUseCase.completePayment(created.merchantUid());
        paymentCompleteUseCase.completePayment(created.merchantUid());
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.USED);
        assertThat(onlyOrder().getPayment().isPaid()).isTrue();
        assertThat(goods.getStockQuantity()).isEqualTo(98);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("리다이렉트와 웹훅이 동시에 성공해도 결제·쿠폰·재고를 한 번만 처리한다")
    void processesConcurrentPaymentResultsOnce() throws Exception {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, created.totalAmount());
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
                return true;
            });
            var second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                paymentUseCase.webhook(event(created, PaymentStatus.PAID));
                return true;
            });
            start.countDown();
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
            assertPaidOnce();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("호출자가 오래된 결제를 먼저 읽었어도 다른 거래의 결제 성공을 재처리하지 않는다")
    void refreshesPaymentPreviouslyReadByCaller() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, created.totalAmount());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var cached = onlyOrder().getPayment();
            assertThat(cached.getPaymentStatus()).isEqualTo(PaymentStatus.READY);
            var executor = Executors.newSingleThreadExecutor();
            try {
                executor.submit(() -> paymentUseCase.webhook(event(created, PaymentStatus.PAID))).get(15, TimeUnit.SECONDS);
                paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            } finally {
                executor.shutdownNow();
            }
        });
        assertPaidOnce();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("고객 전체 환불은 할인 후 실결제액으로 요청하고 쿠폰·재고를 한 번만 복구한다")
    void refundsNetAmountAndRestoresOnce() {
        var created = createPaidOrder();
        var orderId = orderId(created);
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, PaymentStatus.PAID, 0), response(created, PaymentStatus.CANCELLED, created.totalAmount()));
        orderUseCase.cancelOrder(orderId, customer.getId());
        orderUseCase.cancelOrder(orderId, customer.getId());
        paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED));
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESTORED);
        verify(portOnePort, times(1)).cancelPayment(created.merchantUid(), 10109, "고객님 주문 취소");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var refund = entityManager.find(PaymentRefund.class, created.merchantUid());
            assertThat(refund.getRefundedAmount()).isEqualTo(10109);
            assertThat(refund.getStatus()).isEqualTo(RefundStatus.CONFIRMED);
            assertThat(entityManager.find(Order.class, orderId).getTotalPrice()).isEqualTo(11110);
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("환불 응답 유실·조회 실패는 쿠폰을 유지하고 재조회로 취소 확인 시 복구한다")
    void retainsCouponUntilRefundConfirmed() {
        var created = createPaidOrder();
        allowCancellationLookup();
        doThrow(new NotFoundException(com.magambell.server.common.enums.ErrorCode.PAYMENT_NOT_FOUND))
                .when(portOnePort).cancelPayment(eq(created.merchantUid()), eq(10109), any());
        assertThatThrownBy(() -> orderUseCase.cancelOrder(orderId(created), customer.getId()))
                .isInstanceOf(NotFoundException.class);
        assertPaidOnce();
        assertRefundStatus(created, RefundStatus.UNKNOWN);
        assertThatThrownBy(() -> orderUseCase.approveOrder(orderId(created), owner.getId(), ISSUED_AT))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("ORDER_CANCELLATION_PENDING");
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, PaymentStatus.CANCELLED, 10109));
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESTORED);
        verify(portOnePort, times(1)).cancelPayment(eq(created.merchantUid()), eq(10109), any());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("외부 환불 후 내부 알림 실패로 롤백돼도 환불 확인 이력은 남고 재요청 시 외부 환불을 반복하지 않는다")
    void retriesInternalFailureWithoutRefundingAgain() {
        var created = createPaidOrder();
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, PaymentStatus.PAID, 0), response(created, PaymentStatus.CANCELLED, 10109));
        doThrow(new IllegalStateException("알림 실패")).doNothing().when(notificationUseCase).notifyRejectOrder(any());
        var request = new RejectOrderServiceRequest(orderId(created), owner.getId(), RejectReason.STORE_ISSUE);
        assertThatThrownBy(() -> orderUseCase.rejectOrder(request)).isInstanceOf(IllegalStateException.class);
        assertPaidOnce();
        assertRefundStatus(created, RefundStatus.CONFIRMED);
        orderUseCase.rejectOrder(request);
        orderUseCase.rejectOrder(request);
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.REJECTED, CouponHistoryType.RESTORED);
        verify(portOnePort, times(1)).cancelPayment(created.merchantUid(), 10109, "사장님 주문 취소");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("환불 시 만료된 사용 쿠폰은 만료로 복구하며 원래 기한을 연장하지 않는다")
    void restoresExpiredUsedCouponWithoutExtension() {
        var created = createPaidOrder();
        allowCancellationLookup();
        when(clock.instant()).thenReturn(EXPIRES_AT.toInstant(ZoneOffset.UTC));
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, PaymentStatus.CANCELLED, 10109));
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertCancellation(created, MemberCouponStatus.EXPIRED, OrderStatus.CANCELED, CouponHistoryType.RESTORED);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"FAILED", "CANCELLED"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("결제 전 실패·전체 취소 확인은 예약만 해제하고 재고를 늘리지 않는다")
    void releasesPendingOrderOnlyAfterTerminalConfirmation(PaymentStatus remoteStatus) {
        var created = create(coupon.getId());
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenReturn(response(created, remoteStatus, remoteStatus == PaymentStatus.CANCELLED ? 10109 : 0));
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESERVATION_RELEASED);
        verify(portOnePort, never()).cancelPayment(any(), any(), any());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("결제 전 취소는 결제사에서 미결제를 확인하면 환불 없이 바로 취소하고 쿠폰을 해제한다")
    void cancelsUnpaidOrderImmediately() {
        var created = create(coupon.getId());
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.READY, 0));
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESERVATION_RELEASED);
        assertRefundStatus(created, RefundStatus.CONFIRMED);
        verify(portOnePort, org.mockito.Mockito.never()).cancelPayment(any(), any(), any());
        // 취소 직전에 닫힌 결제창의 실패 결과가 뒤늦게 도착해도 취소 상태를 유지한다.
        respond(created, PaymentStatus.FAILED, created.totalAmount());
        paymentUseCase.webhook(event(created, PaymentStatus.FAILED));
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESERVATION_RELEASED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("결제창을 열지 않은 주문도 취소하지만 결제사 장애로 확인하지 못하면 예약을 유지한다")
    void cancelsNeverAttemptedOrderButNotOnProviderFailure() {
        var created = create(coupon.getId());
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid()))
                .thenThrow(new InternalServerException(ErrorCode.PAYMENT_PROVIDER_ERROR))
                .thenThrow(new NotFoundException(ErrorCode.PAYMENT_NOT_FOUND));
        assertThatThrownBy(() -> orderUseCase.cancelOrder(orderId(created), customer.getId()))
                .isInstanceOf(InternalServerException.class);
        assertRefundStatus(created, RefundStatus.UNKNOWN);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
            assertThat(entityManager.find(Order.class, orderId(created)).getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        });
        orderUseCase.cancelOrder(orderId(created), customer.getId());
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESERVATION_RELEASED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("결제가 완료된 주문은 결제사에서 이력을 찾지 못해도 환불 없이 취소하지 않는다")
    void doesNotCancelPaidOrderWithoutRefund() {
        var created = createPaidOrder();
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid())).thenThrow(new NotFoundException(ErrorCode.PAYMENT_NOT_FOUND));
        assertThatThrownBy(() -> orderUseCase.cancelOrder(orderId(created), customer.getId()))
                .isInstanceOf(NotFoundException.class);
        assertRefundStatus(created, RefundStatus.UNKNOWN);
        assertPaidOnce();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("사용 완료 웹훅이 누락됐어도 외부 전체 취소가 확인되면 예약을 해제한다")
    void externalCancellationReleasesUnconfirmedLocalPayment() {
        var created = create(coupon.getId());
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.CANCELLED, 10109));
        paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED));
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESERVATION_RELEASED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("재사용한 쿠폰에 과거 주문의 중복 취소 웹훅이 도착해도 새 예약을 해제하지 않는다")
    void duplicateCancellationProtectsReusedCoupon() {
        var created = createPaidOrder();
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.CANCELLED, 10109));
        paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED));
        var next = create(coupon.getId());
        paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var held = entityManager.find(MemberCoupon.class, coupon.getId());
            assertThat(held.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
            assertThat(held.getReservedOrderId()).isEqualTo(orderId(next));
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("취소 상태여도 전체 환불액이 일치하지 않으면 쿠폰을 복구하지 않는다")
    void refusesPartialOrMissingRefundAmount() {
        var created = createPaidOrder();
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.CANCELLED, 1000));
        assertThatThrownBy(() -> paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED)))
                .isInstanceOf(InvalidRequestException.class);
        assertPaidOnce();
        assertRefundStatus(created, RefundStatus.UNKNOWN);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("자동 취소 중 한 주문의 환불이 실패해도 다음 주문은 독립적으로 처리한다")
    void isolatesAutomaticCancellationTransactions() {
        var first = createPaidOrder();
        var second = create(null);
        respond(second, PaymentStatus.PAID, second.totalAmount());
        paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(second.merchantUid()));
        allowCancellationLookup();
        when(orderQueryPort.findByAutoRejectProcessedOrders(any(), any())).thenAnswer(invocation ->
                entityManager.createQuery("select o from Order o order by o.id", Order.class).getResultList());
        when(portOnePort.getPaymentById(first.merchantUid())).thenThrow(new IllegalStateException("조회 실패"));
        when(portOnePort.getPaymentById(second.merchantUid()))
                .thenReturn(response(second, PaymentStatus.CANCELLED, second.totalAmount()));
        orderUseCase.autoRejectOrdersAfter(ISSUED_AT, ISSUED_AT.plusHours(1));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(entityManager.find(Order.class, orderId(first)).getOrderStatus()).isEqualTo(OrderStatus.PAID);
            var rejected = entityManager.find(Order.class, orderId(second));
            assertThat(rejected.getOrderStatus()).isEqualTo(OrderStatus.REJECTED);
            assertThat(rejected.getRejectReason()).isEqualTo(RejectReason.SYSTEM);
            assertThat(entityManager.find(MemberCoupon.class, coupon.getId()).getStatus()).isEqualTo(MemberCouponStatus.USED);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(98);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"update User u set u.userStatus = 'WITHDRAWN' where u.userRole = 'CUSTOMER'",
            "update Store s set s.approved = 'WAITING'"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("결제 후 고객이 탈퇴하거나 매장 승인이 해제돼도 시스템 거절 시 환불하고 쿠폰과 재고를 복구한다")
    void rejectsPaidOrderAfterCustomerOrStoreBecomesInactive(String statusChange) {
        var created = createPaidOrder();
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                entityManager.createQuery(statusChange).executeUpdate());
        // 상태 조건은 조회 쿼리에 있으므로 실제 어댑터로 검증한다.
        var adapter = new OrderQueryAdapter(orderRepository);
        when(orderQueryPort.findById(anyLong())).thenAnswer(i -> adapter.findById(i.getArgument(0)));
        when(orderQueryPort.findWithAllById(anyLong())).thenAnswer(i -> adapter.findWithAllById(i.getArgument(0)));
        when(orderQueryPort.findByAutoRejectProcessedOrders(any(), any())).thenAnswer(i ->
                adapter.findByAutoRejectProcessedOrders(i.getArgument(0), i.getArgument(1)));
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.PAID, 0),
                response(created, PaymentStatus.CANCELLED, 10109));
        orderUseCase.autoRejectOrdersAfter(LocalDateTime.now().plusDays(1), ISSUED_AT.plusHours(1));
        verify(portOnePort).cancelPayment(created.merchantUid(), 10109, "시스템 주문 취소");
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.REJECTED, CouponHistoryType.RESTORED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("고객 취소와 외부 취소 웹훅이 동시에 도착해도 복구는 한 번만 수행한다")
    void concurrentCancellationRestoresOnce() throws Exception {
        var created = createPaidOrder();
        var id = orderId(created);
        allowCancellationLookup();
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(response(created, PaymentStatus.CANCELLED, 10109));
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                orderUseCase.cancelOrder(id, customer.getId());
                return true;
            });
            var second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                paymentUseCase.webhook(event(created, PaymentStatus.CANCELLED));
                return true;
            });
            start.countDown();
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertCancellation(created, MemberCouponStatus.AVAILABLE, OrderStatus.CANCELED, CouponHistoryType.RESTORED);
    }

    private CreateOrderResponseDTO createPaidOrder() {
        var created = create(coupon.getId());
        respond(created, PaymentStatus.PAID, created.totalAmount());
        paymentUseCase.redirectPaid(new PaymentRedirectPaidServiceRequest(created.merchantUid()));
        return created;
    }

    private Long orderId(CreateOrderResponseDTO created) {
        return Long.valueOf(created.merchantUid().substring("ORDER_".length()));
    }

    private void allowCancellationLookup() {
        when(orderQueryPort.findById(anyLong()))
                .thenAnswer(invocation -> entityManager.find(Order.class, invocation.getArgument(0, Long.class)));
        when(orderQueryPort.findWithAllById(anyLong()))
                .thenAnswer(invocation -> entityManager.find(Order.class, invocation.getArgument(0, Long.class)));
        when(orderQueryPort.findOwnerWithAllById(anyLong()))
                .thenAnswer(invocation -> entityManager.find(Order.class, invocation.getArgument(0, Long.class)));
    }

    private PortOnePaymentResponse response(CreateOrderResponseDTO created, PaymentStatus status, int refunded) {
        return new PortOnePaymentResponse(created.merchantUid(), "transaction", "store", status, OffsetDateTime.now(),
                new PortOnePaymentResponse.Method("card", null, null),
                new PortOnePaymentResponse.Amount(created.totalAmount(), refunded));
    }

    private void assertRefundStatus(CreateOrderResponseDTO created, RefundStatus expected) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                assertThat(entityManager.find(PaymentRefund.class, created.merchantUid()).getStatus()).isEqualTo(expected));
    }

    private void assertCancellation(CreateOrderResponseDTO created, MemberCouponStatus couponStatus,
                                    OrderStatus orderStatus, CouponHistoryType historyType) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var restored = entityManager.find(MemberCoupon.class, coupon.getId());
            assertThat(restored.getStatus()).isEqualTo(couponStatus);
            assertThat(restored.getExpiresAt()).isEqualTo(EXPIRES_AT);
            assertThat(restored.getReservedOrderId()).isNull();
            assertThat(restored.getHistories()).filteredOn(h -> h.getHistoryType() == historyType).hasSize(1);
            var cancelled = entityManager.find(Order.class, orderId(created));
            assertThat(cancelled.getOrderStatus()).isEqualTo(orderStatus);
            assertThat(cancelled.getPayment().getPaymentStatus()).isEqualTo(PaymentStatus.CANCELLED);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(100);
        });
    }

    private void assertPaidOnce() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(onlyOrder().getPayment().isPaid()).isTrue();
            var used = entityManager.find(MemberCoupon.class, coupon.getId());
            assertThat(used.getStatus()).isEqualTo(MemberCouponStatus.USED);
            assertThat(used.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.USED).hasSize(1);
            assertThat(entityManager.find(Goods.class, goods.getId()).getStockQuantity()).isEqualTo(98);
        });
    }

    private void respond(CreateOrderResponseDTO created, PaymentStatus status, int amount) {
        when(portOnePort.getPaymentById(created.merchantUid())).thenReturn(new PortOnePaymentResponse(
                created.merchantUid(), "transaction", "store", status, OffsetDateTime.now(),
                new PortOnePaymentResponse.Method("card", null, null), new PortOnePaymentResponse.Amount(amount)));
    }

    private PortOneWebhookServiceRequest event(CreateOrderResponseDTO created, PaymentStatus status) {
        return new PortOneWebhookServiceRequest(status, null, null, created.merchantUid(), null, null);
    }

    private CreateOrderServiceRequest request(Long couponId) {
        return new CreateOrderServiceRequest(goods.getId(), 2, 11110, ISSUED_AT.plusHours(1), "메모", couponId);
    }

    private CreateOrderResponseDTO create(Long couponId) {
        return orderUseCase.createOrder(request(couponId), customer.getId(), ISSUED_AT);
    }

    private Order onlyOrder() {
        return entityManager.createQuery("select o from Order o", Order.class).getSingleResult();
    }

    private long count(String entityName) {
        return entityManager.createQuery("select count(e) from " + entityName + " e", Long.class).getSingleResult();
    }
}
