package com.magambell.server.order.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.notification.app.port.out.NotificationCommandPort;
import com.magambell.server.notification.app.port.out.NotificationQueryPort;
import com.magambell.server.notification.app.port.out.dto.FcmTokenDTO;
import com.magambell.server.notification.app.service.NotificationService;
import com.magambell.server.notification.app.service.ReviewReminderBatchService;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.magambell.server.notification.infra.FirebaseNotificationSender;
import com.magambell.server.order.adapter.out.persistence.OrderCommandAdapter;
import com.magambell.server.order.adapter.out.persistence.OrderQueryAdapter;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.out.OrderCommandPort;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.order.domain.enums.ReviewReminderStatus;
import com.magambell.server.review.app.port.in.dto.RegisterReviewDTO;
import com.magambell.server.review.app.port.out.ReviewQueryPort;
import com.magambell.server.review.adapter.out.persistence.ReviewQueryAdapter;
import com.magambell.server.review.domain.entity.Review;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.app.port.out.StoreQueryPort;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.app.port.in.dto.UserSocialAccountDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, OrderCommandAdapter.class, OrderQueryAdapter.class,
        ReviewQueryAdapter.class, NotificationService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReviewReminderRepositoryTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 18, 5, 20);
    private static final LocalDateTime END = START.plusMinutes(1);

    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private OrderQueryPort queryPort;
    @Autowired private OrderCommandPort commandPort;
    @Autowired private ReviewQueryPort reviewQueryPort;
    @Autowired private NotificationUseCase notificationUseCase;
    @MockBean private NotificationCommandPort notificationCommandPort;
    @MockBean private NotificationQueryPort notificationQueryPort;
    @MockBean private FirebaseNotificationSender firebaseNotificationSender;
    @MockBean private StoreQueryPort storeQueryPort;
    @MockBean private UserQueryPort userQueryPort;

    private TransactionTemplate transaction;
    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private Long customerId;
    private Long ownerId;
    private Long goodsId;
    private Long storeId;

    @BeforeEach
    void setUp() {
        transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            User customer = createUser("reminder-customer", UserRole.CUSTOMER);
            User owner = createUser("reminder-owner", UserRole.OWNER);
            customerId = customer.getId();
            ownerId = owner.getId();
            Store store = new RegisterStoreDTO("리마인드 매장", "서울시", 37.5, 127.0,
                    "대표", "01012345678", "123123", Bank.KB국민, "123456", List.of(),
                    Approved.APPROVED, owner, null, null).toEntity();
            owner.addStore(store);
            entityManager.persist(store);
            Goods goods = Goods.create(new RegisterGoodsDTO("랜덤박스", START, END.plusHours(8),
                    100, 10000, 10, 9000, store, List.of()));
            store.addGoods(goods);
            entityManager.persist(goods);
            storeId = store.getId();
            goodsId = goods.getId();
        });
    }

    @AfterEach
    void cleanUp() {
        transaction.executeWithoutResult(status -> {
            if (!orderIds.isEmpty()) {
                entityManager.createQuery("delete from Review r where r.orderGoods.id in "
                                + "(select og.id from OrderGoods og where og.order.id in :ids)")
                        .setParameter("ids", orderIds).executeUpdate();
                entityManager.createQuery("delete from OrderGoods og where og.order.id in :ids")
                        .setParameter("ids", orderIds).executeUpdate();
                entityManager.createQuery("delete from Order o where o.id in :ids")
                        .setParameter("ids", orderIds).executeUpdate();
            }
            entityManager.createQuery("delete from StockHistory h where h.goods.id = :id")
                    .setParameter("id", goodsId).executeUpdate();
            entityManager.createQuery("delete from Stock s where s.goods.id = :id")
                    .setParameter("id", goodsId).executeUpdate();
            entityManager.createQuery("delete from Goods g where g.id = :id")
                    .setParameter("id", goodsId).executeUpdate();
            entityManager.createQuery("delete from Store s where s.id = :id")
                    .setParameter("id", storeId).executeUpdate();
            entityManager.createQuery("delete from User u where u.id in :ids")
                    .setParameter("ids", userIds).executeUpdate();
        });
    }

    @Test
    @DisplayName("완료 시각 시작은 포함하고 끝은 제외하며 기존 null 시각은 제외한다")
    void filtersCompletionWindow() {
        Long atStart = createOrder(customerId, START);
        Long inside = createOrder(customerId, START.plusSeconds(59));
        createOrder(customerId, START.minusNanos(1000));
        createOrder(customerId, END);
        createOrder(customerId, null);

        assertThat(candidates(10)).containsExactly(atStart, inside);
    }

    @Test
    @DisplayName("활성 손님의 COMPLETED 주문만 조회하고 처리 권한을 부여한다")
    void excludesOwnersWithdrawnUsersAndOtherStatuses() {
        Long eligible = createOrder(customerId, START);
        Long ownerOrder = createOrder(ownerId, START);
        Long withdrawnId = transaction.execute(status -> {
            User user = createUser("withdrawn", UserRole.CUSTOMER);
            user.withdraw();
            return user.getId();
        });
        Long withdrawnOrder = createOrder(withdrawnId, START);
        List<Long> excluded = new ArrayList<>(List.of(ownerOrder, withdrawnOrder));
        for (OrderStatus status : OrderStatus.values()) {
            if (status != OrderStatus.COMPLETED) {
                Long id = createOrder(customerId, START);
                setOrderStatus(id, status);
                excluded.add(id);
            }
        }

        assertThat(candidates(20)).containsExactly(eligible);
        excluded.forEach(id -> assertThat(claim(id)).isFalse());
    }

    @Test
    @DisplayName("ACTIVE 및 삭제된 리뷰가 있는 주문 모두 조회와 처리에서 제외한다")
    void excludesReviewHistoryRegardlessOfDeletion() {
        Long active = createOrder(customerId, START);
        Long deleted = createOrder(customerId, START);
        addReview(active, false);
        addReview(deleted, true);

        assertThat(candidates(10)).isEmpty();
        assertThat(claim(active)).isFalse();
        assertThat(claim(deleted)).isFalse();
        assertThat(hasReviewHistory(active)).isTrue();
        assertThat(hasReviewHistory(deleted)).isTrue();
    }

    @Test
    @DisplayName("조회 후 리뷰 작성이나 주문 상태 변경이 발생하면 처리할 수 없다")
    void rechecksEligibilityAfterSelection() {
        Long reviewed = createOrder(customerId, START);
        Long canceled = createOrder(customerId, START);
        assertThat(candidates(10)).hasSize(2);
        assertThat(hasReviewHistory(reviewed)).isFalse();

        addReview(reviewed, true);
        setOrderStatus(canceled, OrderStatus.CANCELED);

        assertThat(claim(reviewed)).isFalse();
        assertThat(claim(canceled)).isFalse();
    }

    @Test
    @DisplayName("완료 시각과 주문 ID 순으로 조회하고 조회 개수를 제한한다")
    void limitsCandidatesInStableOrder() {
        Long later = createOrder(customerId, START.plusSeconds(30));
        Long first = createOrder(customerId, START);
        Long second = createOrder(customerId, START);

        assertThat(candidates(2)).containsExactly(first, second);
        assertThat(candidates(3)).containsExactly(first, second, later);
    }

    @Test
    @DisplayName("처리 권한은 한 번만 확보할 수 있고 이후 조회에서 제외된다")
    void processesOnlyOnce() {
        Long id = createOrder(customerId, START);

        assertThat(claim(id)).isTrue();
        assertThat(claim(id)).isFalse();
        assertThat(candidates(10)).isEmpty();
        assertThat(reminderStatus(id)).isEqualTo(ReviewReminderStatus.PROCESSED);
    }

    @Test
    @DisplayName("발송 구간 밖의 주문은 처리 상태를 변경하지 않는다")
    void cannotClaimOutsideWindow() {
        Long id = createOrder(customerId, END);

        assertThat(claim(id)).isFalse();
        assertThat(reminderStatus(id)).isEqualTo(ReviewReminderStatus.NOT_PROCESSED);
    }

    @Test
    @DisplayName("호출자 트랜잭션이 롤백되어도 처리 상태는 독립적으로 커밋된다")
    void commitsBeforeCallerTransactionFinishes() {
        Long id = createOrder(customerId, START);

        transaction.executeWithoutResult(status -> {
            assertThat(claim(id)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(reminderStatus(id)).isEqualTo(ReviewReminderStatus.PROCESSED);
        assertThat(claim(id)).isFalse();
    }

    @Test
    @DisplayName("동시에 같은 주문을 처리해도 한 요청만 권한을 확보한다")
    void onlyOneConcurrentClaimSucceeds() throws Exception {
        Long id = createOrder(customerId, START);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var task = (java.util.concurrent.Callable<Boolean>) () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent claim did not start");
                }
                return claim(id);
            };
            var first = executor.submit(task);
            var second = executor.submit(task);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @DisplayName("실제 처리 상태 커밋 후 일반 토큰으로 발송하고 같은 주문은 재발송하지 않는다")
    void sendsOnlyOnceWithCommittedClaim() throws Exception {
        Long id = createOrder(customerId, START);
        Long orderGoodsId = transaction.execute(status -> entityManager.find(Order.class, id)
                .getOrderGoodsList().get(0).getId());
        when(notificationQueryPort.findWithAllByUserIdAndStoreIsNull(any(User.class)))
                .thenReturn(new FcmTokenDTO(1L, "customer-token", customerId, null, null));

        notificationUseCase.notifyReviewReminder(id, START, END);
        notificationUseCase.notifyReviewReminder(id, START, END);

        assertThat(reminderStatus(id)).isEqualTo(ReviewReminderStatus.PROCESSED);
        verify(firebaseNotificationSender).send("customer-token", "바이트픽",
                "리마인드 매장 어떠셨어요? 리뷰를 남겨주세요", Map.of(
                        "type", "REVIEW_REMINDER", "orderId", id.toString(),
                        "orderGoodsId", orderGoodsId.toString(), "storeId", storeId.toString()));
    }

    @Test
    @DisplayName("토큰이 없어도 실제 처리 상태는 유지되며 기존 주문을 읽은 호출자가 롤백해도 재처리하지 않는다")
    void missingTokenRemainsProcessedAfterOuterRollback() {
        Long id = createOrder(customerId, START);

        transaction.executeWithoutResult(status -> {
            entityManager.find(Order.class, id);
            notificationUseCase.notifyReviewReminder(id, START, END);
            status.setRollbackOnly();
        });

        notificationUseCase.notifyReviewReminder(id, START, END);
        assertThat(reminderStatus(id)).isEqualTo(ReviewReminderStatus.PROCESSED);
        verify(notificationQueryPort).findWithAllByUserIdAndStoreIsNull(any(User.class));
        verifyNoInteractions(firebaseNotificationSender);
    }

    @Test
    @DisplayName("배치용 조회는 ID 순으로 다음 묶음을 읽고 미처리 상태로 남은 이전 ID도 다시 포함하지 않는다")
    void paginatesCandidatesByIdWithoutRevisitingPreviousOrders() {
        Long first = createOrder(customerId, START.plusSeconds(30));
        Long second = createOrder(customerId, START);
        Long third = createOrder(customerId, START.plusSeconds(10));
        Long reviewed = createOrder(customerId, START);
        addReview(reviewed, true);
        Long processed = createOrder(customerId, START);
        claim(processed);
        createOrder(customerId, END);

        List<Long> firstBatch = queryPort.findReviewReminderOrderIdsAfter(START, END, null, 2);
        List<Long> secondBatch = queryPort.findReviewReminderOrderIdsAfter(START, END, second, 2);

        assertThat(firstBatch).containsExactly(first, second);
        assertThat(secondBatch).containsExactly(third);
        assertThat(queryPort.findReviewReminderOrderIdsAfter(START, END, third, 2)).isEmpty();
        assertThat(reminderStatus(first)).isEqualTo(ReviewReminderStatus.NOT_PROCESSED);
    }

    @Test
    @DisplayName("페이지 조회 실패 후 구간을 재조회해도 발송 실패를 포함한 PROCESSED 주문은 재발송하지 않는다")
    void resumesFailedPageWithoutResendingProcessedOrders() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            ids.add(createOrder(customerId, START));
        }
        OrderQueryPort flakyQueryPort = mock(OrderQueryPort.class, delegatesTo(queryPort));
        doThrow(new IllegalStateException("Second page unavailable"))
                .when(flakyQueryPort).findReviewReminderOrderIdsAfter(START, END, ids.get(99), 100);
        when(notificationQueryPort.findWithAllByUserIdAndStoreIsNull(any(User.class)))
                .thenReturn(new FcmTokenDTO(1L, "customer-token", customerId, null, null));
        FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
        when(failure.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNAVAILABLE);
        doThrow(failure).doNothing().when(firebaseNotificationSender).send(any(), any(), any(), any());
        ReviewReminderBatchService batch = new ReviewReminderBatchService(flakyQueryPort, notificationUseCase);

        assertThatThrownBy(() -> batch.notifyReviewReminders(END.plusHours(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(reminderStatus(ids.get(0))).isEqualTo(ReviewReminderStatus.PROCESSED);
        assertThat(reminderStatus(ids.get(100))).isEqualTo(ReviewReminderStatus.NOT_PROCESSED);

        batch.notifyReviewReminders(END.plusHours(1).plusMinutes(1));

        verify(flakyQueryPort).findReviewReminderOrderIdsAfter(START, END.plusMinutes(1), null, 100);
        verify(firebaseNotificationSender, times(101)).send(any(), any(), any(), any());
        assertThat(candidates(200)).isEmpty();
    }

    private User createUser(final String name, final UserRole role) {
        User user = new UserSocialAccountDTO(name + "@test.com", name, name, "01012345678",
                ProviderType.KAKAO, name, role).toUser();
        entityManager.persist(user);
        userIds.add(user.getId());
        return user;
    }

    private Long createOrder(final Long userId, final LocalDateTime completedAt) {
        return transaction.execute(status -> {
            Order order = Order.create(new CreateOrderDTO(entityManager.find(User.class, userId),
                    entityManager.find(Goods.class, goodsId), 1, 9000, END, "리마인드 테스트"),
                    OrderStatus.COMPLETED);
            if (completedAt != null) {
                order.completed(completedAt);
            }
            entityManager.persist(order);
            orderIds.add(order.getId());
            return order.getId();
        });
    }

    private void addReview(final Long orderId, final boolean deleted) {
        transaction.executeWithoutResult(status -> {
            Order order = entityManager.find(Order.class, orderId);
            var orderGoods = order.getOrderGoodsList().get(0);
            Review review = Review.create(new RegisterReviewDTO(orderGoods.getId(), 3, "리뷰",
                    List.of(), order.getUser(), orderGoods));
            if (deleted) {
                review.delete();
            }
            entityManager.persist(review);
        });
    }

    private void setOrderStatus(final Long id, final OrderStatus orderStatus) {
        transaction.executeWithoutResult(status -> entityManager.createQuery(
                        "update Order o set o.orderStatus = :status where o.id = :id")
                .setParameter("status", orderStatus).setParameter("id", id).executeUpdate());
    }

    private List<Long> candidates(final int limit) {
        return transaction.execute(status -> queryPort.findReviewReminderOrderIds(START, END, limit));
    }

    private boolean claim(final Long id) {
        return commandPort.tryProcessReviewReminder(id, START, END);
    }

    private boolean hasReviewHistory(final Long id) {
        return transaction.execute(status -> reviewQueryPort.existsReviewHistoryByOrderId(id));
    }

    private ReviewReminderStatus reminderStatus(final Long id) {
        return transaction.execute(status -> entityManager.find(Order.class, id).getReviewReminderStatus());
    }
}
