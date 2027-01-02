package com.magambell.server.order.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.app.port.in.dto.CreatePaymentDTO;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.payment.domain.enums.PaymentCompletionType;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.entity.StoreImage;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.app.port.in.dto.UserSocialAccountDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
class OrderListPaginationTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 12, 0);
    private static final List<String> IMAGE_NAMES = List.of("store-1.jpg", "store-2.jpg", "store-3.jpg");

    @Autowired
    private TestEntityManager entityManager;
    @Autowired
    private OrderRepository orderRepository;

    private User customer;
    private User owner;
    private Store store;
    private Goods goods;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        now = LocalDateTime.now(ZoneOffset.UTC);
        customer = createUser("customer", UserRole.CUSTOMER);
        owner = createUser("owner", UserRole.OWNER);
        store = new RegisterStoreDTO(
                "테스트 매점", "서울시", 37.5, 127.0, "대표", "01012345678", "123123",
                Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null
        ).toEntity();
        owner.addStore(store);
        entityManager.persist(store);

        goods = Goods.create(new RegisterGoodsDTO(
                "랜덤박스", now, now.plusHours(8), 100, 10000, 10, 9000, store, List.of()
        ));
        store.addGoods(goods);
        entityManager.persist(goods);
    }

    @Test
    @DisplayName("가게 이미지가 여러 장이어도 주문 단위로 페이징하고 마지막·빈 페이지를 반환한다")
    void paginatesOrdersWithoutDuplicatesAcrossPages() {
        addStoreImages();
        List<Long> expectedIds = IntStream.range(0, 5)
                .mapToObj(i -> createOrder(customer, OrderStatus.COMPLETED, 3,
                        now.plusDays(1), CREATED_AT).getId())
                .sorted(Comparator.reverseOrder())
                .toList();

        List<OrderListDTO> firstPage = getPage(0, 2);
        List<OrderListDTO> secondPage = getPage(1, 2);
        List<OrderListDTO> lastPage = getPage(2, 2);

        assertThat(firstPage).extracting(OrderListDTO::orderId).containsExactlyElementsOf(expectedIds.subList(0, 2));
        assertThat(secondPage).extracting(OrderListDTO::orderId).containsExactlyElementsOf(expectedIds.subList(2, 4));
        assertThat(lastPage).extracting(OrderListDTO::orderId).containsExactly(expectedIds.get(4));
        assertThat(Stream.of(firstPage, secondPage, lastPage).flatMap(List::stream)
                .map(OrderListDTO::orderId).toList()).doesNotHaveDuplicates();
        assertThat(getPage(3, 2)).isEmpty();
    }

    @Test
    @DisplayName("페이지 크기보다 이미지가 많아도 모든 이미지를 반환하고 상품·수량은 중복되지 않는다")
    void returnsAllImagesAndOneGoodsWithOriginalQuantity() {
        addStoreImages();
        Order order = createOrder(customer, OrderStatus.PAID, 3, now.plusDays(1), CREATED_AT);
        Long orderGoodsId = order.getOrderGoodsList().get(0).getId();

        List<OrderListDTO> page = getPage(0, 1);

        assertThat(page).hasSize(1);
        OrderListDTO dto = page.get(0);
        assertThat(dto.orderId()).isEqualTo(order.getId());
        assertThat(dto.imageUrls()).containsExactlyInAnyOrderElementsOf(IMAGE_NAMES);
        assertThat(dto.goodsList()).containsExactly(
                new OrderListDTO.OrderGoodsInfo(orderGoodsId, "랜덤박스", 3, 9000));
        assertThat(getPage(1, 1)).isEmpty();
    }

    @Test
    @DisplayName("이미지가 없는 가게의 주문도 상품과 함께 조회된다")
    void includesOrdersWithoutStoreImages() {
        Order order = createOrder(customer, OrderStatus.PAID, 2, now.plusDays(1), CREATED_AT);

        List<OrderListDTO> page = getPage(0, 1);

        assertThat(page).extracting(OrderListDTO::orderId).containsExactly(order.getId());
        assertThat(page.get(0).goodsList()).singleElement()
                .satisfies(item -> assertThat(item.quantity()).isEqualTo(2));
    }

    @Test
    @DisplayName("상태·픽업시간 우선순위와 생성일 내림차순 정렬이 페이지를 넘어 유지된다")
    void preservesBusinessSortOrderAcrossPages() {
        addStoreImages();
        Order completedOld = createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT);
        Order paid = createOrder(customer, OrderStatus.PAID, 1, now.plusDays(1), CREATED_AT.minusDays(1));
        Order acceptedFuture = createOrder(customer, OrderStatus.ACCEPTED, 1,
                now.plusDays(1), CREATED_AT.plusDays(2));
        Order acceptedPast = createOrder(customer, OrderStatus.ACCEPTED, 1,
                now.minusDays(1), CREATED_AT.minusDays(2));
        Order completedNew = createOrder(customer, OrderStatus.COMPLETED, 1,
                now.plusDays(1), CREATED_AT.plusDays(3));

        List<Long> actualIds = IntStream.range(0, 3)
                .mapToObj(page -> getPage(page, 2))
                .flatMap(List::stream)
                .map(OrderListDTO::orderId)
                .toList();

        assertThat(actualIds).containsExactly(acceptedPast.getId(), acceptedFuture.getId(),
                paid.getId(), completedNew.getId(), completedOld.getId());
    }

    @Test
    @DisplayName("조회 대상이 아닌 상태와 다른 고객의 주문은 페이지 공간을 차지하지 않는다")
    void filtersOrdersBeforePagination() {
        Order visible = createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT);
        createOrder(customer, OrderStatus.PENDING, 1, now.plusDays(1), CREATED_AT.plusDays(1));
        createOrder(customer, OrderStatus.FAILED, 1, now.plusDays(1), CREATED_AT.plusDays(1));
        User otherCustomer = createUser("other", UserRole.CUSTOMER);
        createOrder(otherCustomer, OrderStatus.ACCEPTED, 1, now.minusDays(1), CREATED_AT);

        assertThat(getPage(0, 1)).extracting(OrderListDTO::orderId).containsExactly(visible.getId());
        assertThat(getPage(1, 1)).isEmpty();
    }

    @Test
    @DisplayName("결제하지 않고 취소한 주문만 고객과 사장님 목록에서 제외하고 환불 중이거나 환불된 주문은 노출한다")
    void excludesOnlyOrdersCanceledWithoutPayment() {
        createCanceledOrder(false, null);
        createCanceledOrder(false, refund -> refund.confirm(0));
        Order paid = createCanceledOrder(true, null);
        Order paidAndRefunded = createCanceledOrder(true, refund -> refund.confirm(9000));
        Order refundRequested = createCanceledOrder(false, refund -> { });
        Order refundUnknown = createCanceledOrder(false, refund -> refund.markUnknown("TimeoutException"));
        Order lateRefunded = createCanceledOrder(false, refund -> refund.confirm(9000));
        Long[] visibleIds = Stream.of(paid, paidAndRefunded, refundRequested, refundUnknown, lateRefunded)
                .map(Order::getId).toArray(Long[]::new);

        assertThat(getPage(0, 10)).extracting(OrderListDTO::orderId).containsExactlyInAnyOrder(visibleIds);
        assertThat(getOwnerPage(0, 10, null)).extracting(OrderStoreListDTO::orderId)
                .containsExactlyInAnyOrder(visibleIds);
        assertThat(getOwnerPage(0, 10, OrderStatus.CANCELED)).extracting(OrderStoreListDTO::orderId)
                .containsExactlyInAnyOrder(visibleIds);
    }

    @Test
    @DisplayName("결제하지 않고 취소한 주문은 고객과 사장님 목록의 페이지 공간을 차지하지 않는다")
    void excludesUnpaidCanceledOrdersBeforePagination() {
        Order older = createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT.minusDays(2));
        Order newer = createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT.minusDays(1));
        createCanceledOrder(false, refund -> refund.confirm(0));
        createCanceledOrder(false, refund -> refund.confirm(0));

        assertThat(getPage(0, 1)).extracting(OrderListDTO::orderId).containsExactly(newer.getId());
        assertThat(getPage(1, 1)).extracting(OrderListDTO::orderId).containsExactly(older.getId());
        assertThat(getPage(2, 1)).isEmpty();
        assertThat(getOwnerPage(0, 1, null)).extracting(OrderStoreListDTO::orderId).containsExactly(newer.getId());
        assertThat(getOwnerPage(1, 1, null)).extracting(OrderStoreListDTO::orderId).containsExactly(older.getId());
        assertThat(getOwnerPage(2, 1, null)).isEmpty();
    }

    @Test
    @DisplayName("탈퇴한 고객의 주문은 조회되지 않는다")
    void excludesWithdrawnCustomerOrders() {
        createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT);
        customer.withdraw();

        assertThat(getPage(0, 10)).isEmpty();
    }

    @Test
    @DisplayName("픽업 완료 시각을 DB에 저장하고 이미지가 여러 장인 주문 목록에도 반환한다")
    void returnsPersistedCompletedAt() {
        addStoreImages();
        Order order = createOrder(customer, OrderStatus.ACCEPTED, 1, now.plusDays(1), CREATED_AT);
        LocalDateTime completedAt = LocalDateTime.of(2026, 12, 17, 5, 20, 35);
        order.completed(completedAt);

        List<OrderListDTO> page = getPage(0, 10);

        assertThat(page).singleElement().satisfies(dto -> {
            assertThat(dto.orderStatus()).isEqualTo(OrderStatus.COMPLETED);
            assertThat(dto.completedAt()).isEqualTo(completedAt);
        });
    }

    @Test
    @DisplayName("기존 완료 주문과 미완료 주문의 완료 시각은 null로 반환한다")
    void preservesNullCompletedAtForLegacyAndIncompleteOrders() {
        createOrder(customer, OrderStatus.COMPLETED, 1, now.plusDays(1), CREATED_AT);
        createOrder(customer, OrderStatus.PAID, 1, now.plusDays(1), CREATED_AT);

        List<OrderListDTO> page = getPage(0, 10);

        assertThat(page).hasSize(2);
        assertThat(page).allSatisfy(dto -> assertThat(dto.completedAt()).isNull());
    }

    private User createUser(final String name, final UserRole role) {
        User user = new UserSocialAccountDTO(name + "@test.com", name, name, "01012345678",
                ProviderType.KAKAO, name, role).toUser();
        entityManager.persist(user);
        return user;
    }

    private void addStoreImages() {
        for (int i = 0; i < IMAGE_NAMES.size(); i++) {
            StoreImage image = StoreImage.create(IMAGE_NAMES.get(i), i);
            store.addStoreImage(image);
            entityManager.persist(image);
        }
    }

    private Order createOrder(final User user, final OrderStatus status, final int quantity,
                              final LocalDateTime pickupTime, final LocalDateTime createdAt) {
        Order order = Order.create(new CreateOrderDTO(user, goods, quantity, 9000 * quantity,
                pickupTime, "페이징 테스트"), status);
        entityManager.persistAndFlush(order);
        // 생성 시각을 고정해 실행 속도나 DB 시간 정밀도에 의존하지 않고 정렬을 검증한다.
        entityManager.getEntityManager().createQuery(
                        "update Order o set o.createdAt = :createdAt where o.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", order.getId())
                .executeUpdate();
        return order;
    }

    /** refundResult가 null이면 환불 기록이 없는 주문을 만든다. */
    private Order createCanceledOrder(final boolean paid, final Consumer<PaymentRefund> refundResult) {
        Order order = createOrder(customer, OrderStatus.PENDING, 1, now.plusDays(1), CREATED_AT);
        Payment payment = new CreatePaymentDTO(order, 9000, PaymentStatus.READY).toPayment();
        if (paid) {
            payment.completeTestPayment();
        }
        order.cancelled(PaymentCompletionType.REDIRECT);
        entityManager.persist(payment);
        if (refundResult != null) {
            PaymentRefund refund = PaymentRefund.request(payment.getMerchantUid(), 9000, "고객님 주문 취소", null);
            refundResult.accept(refund);
            entityManager.persist(refund);
        }
        return order;
    }

    private List<OrderStoreListDTO> getOwnerPage(final int page, final int size, final OrderStatus status) {
        entityManager.flush();
        entityManager.clear();
        return orderRepository.getOrderStoreList(PageRequest.of(page, size), owner.getId(), status);
    }

    private List<OrderListDTO> getPage(final int page, final int size) {
        entityManager.flush();
        entityManager.clear();
        return orderRepository.getOrderList(PageRequest.of(page, size), customer.getId());
    }
}
