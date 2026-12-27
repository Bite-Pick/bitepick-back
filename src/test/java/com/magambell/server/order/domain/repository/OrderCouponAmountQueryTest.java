package com.magambell.server.order.domain.repository;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.out.response.OrderDetailDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderRefundStatus;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.app.port.in.dto.CreatePaymentDTO;
import com.magambell.server.payment.app.port.out.response.SalesAmountDetailDTO;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.domain.repository.PaymentRepository;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.entity.StoreImage;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class})
class OrderCouponAmountQueryTest {

    @Autowired private TestEntityManager entityManager;
    @Autowired private OrderRepository orderRepository;
    @Autowired private PaymentRepository paymentRepository;

    private User customer;
    private User owner;
    private Store store;
    private Goods goods;

    @BeforeEach
    void setUp() {
        customer = entityManager.persist(customer("customer"));
        owner = entityManager.persist(user("owner", UserRole.OWNER));
        store = new RegisterStoreDTO("테스트 매장", "서울", 37.5, 127.0, "대표", "01012345678", "123123",
                Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null).toEntity();
        owner.addStore(store);
        entityManager.persist(store);
        for (int i = 0; i < 2; i++) {
            StoreImage image = StoreImage.create("store-" + i + ".jpg", i);
            store.addStoreImage(image);
            entityManager.persist(image);
        }
        goods = Goods.create(new RegisterGoodsDTO("바이트백", ISSUED_AT, ISSUED_AT.plusHours(8),
                100, 10000, 45, 5555, store, List.of()));
        store.addGoods(goods);
        entityManager.persist(goods);
    }

    @Test
    @DisplayName("쿠폰 주문은 할인 전 금액을 유지하고 고객과 매장 응답에 할인 내역을 각각 제공한다")
    void returnsCouponAmounts() {
        Order order = paidOrder(true);
        flushAndClear();

        assertThat(orderRepository.getOrderList(PageRequest.of(0, 10), customer.getId())).singleElement()
                .satisfies(dto -> {
                    assertThat(dto.totalPrice()).isEqualTo(11110);
                    assertThat(dto.couponDiscountAmount()).isEqualTo(1001);
                    assertThat(dto.paymentAmount()).isEqualTo(10109);
                    assertThat(dto.discount()).isEqualTo(45);
                    assertThat(dto.imageUrls()).hasSize(2);
                });
        OrderDetailDTO detail = detail(order);
        assertThat(detail.totalPrice()).isEqualTo(11110);
        assertThat(detail.couponDiscountAmount()).isEqualTo(1001);
        assertThat(detail.paymentAmount()).isEqualTo(10109);
        assertThat(detail.toResponse().refundStatus()).isNull();
        assertThat(detail.toResponse().refundAmount()).isNull();
        OrderStoreListDTO ownerOrder = ownerOrder();
        assertThat(ownerOrder.totalPrice()).isEqualTo(11110);
        assertThat(ownerOrder.couponDiscountAmount()).isEqualTo(1001);
        assertThat(ownerOrder.paymentAmount()).isEqualTo(10109);
        assertThat(ownerOrder.platformDiscountAmount()).isEqualTo(701);
        assertThat(ownerOrder.storeDiscountAmount()).isEqualTo(300);
    }

    @Test
    @DisplayName("결제 금액 컬럼이 없던 기존 주문은 할인 0원과 기존 주문 금액으로 응답한다")
    void fallsBackForLegacyOrders() {
        Order order = paidOrder(false);
        entityManager.flush();
        entityManager.getEntityManager().createQuery("update Order o set o.paymentAmount = null").executeUpdate();
        entityManager.clear();

        assertThat(orderRepository.getOrderList(PageRequest.of(0, 10), customer.getId())).singleElement()
                .satisfies(dto -> {
                    assertThat(dto.couponDiscountAmount()).isZero();
                    assertThat(dto.paymentAmount()).isEqualTo(11110);
                });
        assertThat(detail(order).paymentAmount()).isEqualTo(11110);
        assertThat(ownerOrder().paymentAmount()).isEqualTo(11110);
        assertThat(ownerOrder().platformDiscountAmount()).isZero();
    }

    @Test
    @DisplayName("환불은 처리 중과 완료를 구분하고 결제 없이 취소한 주문에는 환불 내역을 표시하지 않는다")
    void returnsRefundDetail() {
        Order order = paidOrder(true);
        PaymentRefund refund = PaymentRefund.request(order.getPayment().getMerchantUid(), 10109, "고객님 주문 취소", null);
        refund.markUnknown("TimeoutException");
        entityManager.persist(refund);
        flushAndClear();
        assertRefund(order, OrderRefundStatus.PENDING, 0);

        entityManager.find(PaymentRefund.class, refund.getMerchantUid()).confirm(10109);
        flushAndClear();
        assertRefund(order, OrderRefundStatus.COMPLETED, 10109);

        Order unpaid = paidOrder(false);
        PaymentRefund withoutPayment = PaymentRefund.request(unpaid.getPayment().getMerchantUid(), 11110, "고객님 주문 취소", null);
        withoutPayment.confirm(0);
        entityManager.persist(withoutPayment);
        flushAndClear();
        assertRefund(unpaid, null, null);
    }

    @Test
    @DisplayName("매출은 고객 결제액의 의미를 유지하고 주문 금액과 부담 주체별 할인액을 따로 집계한다")
    void separatesSalesAndDiscountBurden() {
        LocalDateTime monthStart = LocalDateTime.of(2026, 2, 1, 0, 0);
        setPaidAt(paidOrder(true), monthStart.minusDays(1));
        setPaidAt(paidOrder(false), monthStart.plusDays(1));
        flushAndClear();

        var summary = paymentRepository.getStoreSalesSummary(store.getId(), monthStart, monthStart.plusDays(10));

        assertThat(summary.totalAmount()).isEqualTo(10109L + 11110L);
        assertThat(summary.totalDetail()).isEqualTo(new SalesAmountDetailDTO(22220L, 1001L, 701L, 300L));
        assertThat(summary.monthlyAmount()).isEqualTo(11110L);
        assertThat(summary.monthlyDetail()).isEqualTo(new SalesAmountDetailDTO(11110L, 0L, 0L, 0L));
        assertThat(paymentRepository.getStoreSalesSummary(-1L, monthStart, monthStart.plusDays(10)).totalDetail())
                .isEqualTo(SalesAmountDetailDTO.EMPTY);
    }

    private Order paidOrder(boolean withCoupon) {
        Order order = Order.create(new CreateOrderDTO(customer, goods, 2, 11110, ISSUED_AT.plusHours(1), "메모"),
                OrderStatus.PENDING);
        entityManager.persistAndFlush(order);
        if (withCoupon) {
            CouponPolicy policy = entityManager.persist(CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER));
            var version = entityManager.persist(policy.createVersion(terms().discountValue(1001)
                    .costBearer(CouponCostBearer.SHARED).platformSharePercent(70).storeSharePercent(30).build()));
            MemberCoupon coupon = entityManager.persistAndFlush(MemberCoupon.create(customer, version,
                    CouponIssueSource.MANUAL, "fixture", ISSUED_AT, EXPIRES_AT));
            order.applyReservedCoupon(coupon, coupon.reserveForOrder(order.getId(), 11110, ISSUED_AT));
        }
        Payment payment = new CreatePaymentDTO(order, order.getPaymentAmount(), PaymentStatus.READY).toPayment();
        payment.completeTestPayment();
        entityManager.persistAndFlush(payment);
        return order;
    }

    private void setPaidAt(Order order, LocalDateTime paidAt) {
        entityManager.getEntityManager().createQuery("update Payment p set p.paidAt = :paidAt where p.order.id = :id")
                .setParameter("paidAt", paidAt).setParameter("id", order.getId()).executeUpdate();
    }

    private OrderDetailDTO detail(Order order) {
        return orderRepository.getOrderDetail(order.getId(), customer.getId()).orElseThrow();
    }

    private OrderStoreListDTO ownerOrder() {
        List<OrderStoreListDTO> orders = orderRepository.getOrderStoreList(PageRequest.of(0, 10), owner.getId(), null);
        assertThat(orders).hasSize(1);
        return orders.getFirst();
    }

    private void assertRefund(Order order, OrderRefundStatus status, Integer amount) {
        var response = detail(order).toResponse();
        assertThat(response.refundStatus()).isEqualTo(status);
        assertThat(response.refundAmount()).isEqualTo(amount);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
