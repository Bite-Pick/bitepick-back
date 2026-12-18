package com.magambell.server.notification.app.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.notification.app.port.out.NotificationCommandPort;
import com.magambell.server.notification.app.port.out.NotificationQueryPort;
import com.magambell.server.notification.app.port.out.dto.FcmTokenDTO;
import com.magambell.server.notification.infra.FirebaseNotificationSender;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.app.port.out.OrderCommandPort;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.review.app.port.out.ReviewQueryPort;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.app.port.out.StoreQueryPort;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.app.port.in.dto.UserSocialAccountDTO;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ReviewReminderNotificationTest {

    private static final Long ORDER_ID = 99L;
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 18, 5, 20);
    private static final LocalDateTime END = START.plusMinutes(1);
    private static final FcmTokenDTO TOKEN = new FcmTokenDTO(1L, "customer-token", 10L, null, null);
    private static final Map<String, String> DATA = Map.of(
            "type", "REVIEW_REMINDER", "orderId", "99", "orderGoodsId", "88", "storeId", "77");

    @Mock private NotificationCommandPort notificationCommandPort;
    @Mock private NotificationQueryPort notificationQueryPort;
    @Mock private FirebaseNotificationSender firebaseNotificationSender;
    @Mock private StoreQueryPort storeQueryPort;
    @Mock private UserQueryPort userQueryPort;
    @Mock private OrderQueryPort orderQueryPort;
    @Mock private OrderCommandPort orderCommandPort;
    @Mock private ReviewQueryPort reviewQueryPort;
    @InjectMocks private NotificationService service;

    private User customer;
    private Order order;

    @BeforeEach
    void setUp() {
        customer = new UserSocialAccountDTO("customer@test.com", "고객", "고객", "01012345678",
                ProviderType.KAKAO, "customer", UserRole.CUSTOMER).toUser();
        User owner = new UserSocialAccountDTO("owner@test.com", "사장님", "사장님", "01012345678",
                ProviderType.KAKAO, "owner", UserRole.OWNER).toUser();
        Store store = new RegisterStoreDTO("테스트 매장", "서울시", 37.5, 127.0,
                "대표", "01012345678", "123123", Bank.KB국민, "123456", List.of(),
                Approved.APPROVED, owner, null, null).toEntity();
        owner.addStore(store);
        Goods goods = Goods.create(new RegisterGoodsDTO("랜덤박스", START, END.plusHours(8),
                100, 10000, 10, 9000, store, List.of()));
        store.addGoods(goods);
        order = Order.create(new CreateOrderDTO(customer, goods, 1, 9000, END, "리마인드"), OrderStatus.ACCEPTED);
        order.completed(START);
        ReflectionTestUtils.setField(order, "id", ORDER_ID);
        ReflectionTestUtils.setField(order.getOrderGoodsList().get(0), "id", 88L);
        ReflectionTestUtils.setField(store, "id", 77L);
    }

    @Test
    @DisplayName("처리 권한 확보 후 새로 조회하고 지정된 문구와 payload로 한 번 발송한다")
    void sendsReminderAfterClaimAndFinalReviewCheck() throws Exception {
        givenReadyToSend();

        notifyReminder();

        var calls = inOrder(orderCommandPort, orderQueryPort, notificationQueryPort, reviewQueryPort,
                firebaseNotificationSender);
        calls.verify(orderCommandPort).tryProcessReviewReminder(ORDER_ID, START, END);
        calls.verify(orderQueryPort).findById(ORDER_ID);
        calls.verify(notificationQueryPort).findWithAllByUserIdAndStoreIsNull(customer);
        calls.verify(reviewQueryPort).existsReviewHistoryByOrderId(ORDER_ID);
        calls.verify(firebaseNotificationSender).send("customer-token", "바이트픽",
                "테스트 매장 어떠셨어요? 리뷰를 남겨주세요", DATA);
        verifyNoInteractions(notificationCommandPort);
    }

    @Test
    @DisplayName("처리 권한이 없으면 주문 조회와 발송을 하지 않는다")
    void skipsWithoutClaim() {
        notifyReminder();

        verifyNoInteractions(orderQueryPort, notificationQueryPort, reviewQueryPort, firebaseNotificationSender);
    }

    @Test
    @DisplayName("권한 확보 후 주문 상태가 변경되면 발송하지 않는다")
    void skipsChangedOrderStatus() {
        givenClaimedOrder();
        order.failed();

        notifyReminder();

        verifyNoInteractions(notificationQueryPort, firebaseNotificationSender);
    }

    @Test
    @DisplayName("사장님 계정이나 탈퇴한 손님으로 변경되면 발송하지 않는다")
    void skipsOwnerOrWithdrawnCustomer() {
        givenClaimedOrder();
        ReflectionTestUtils.setField(customer, "userRole", UserRole.OWNER);
        notifyReminder();
        ReflectionTestUtils.setField(customer, "userRole", UserRole.CUSTOMER);
        customer.withdraw();
        notifyReminder();

        verifyNoInteractions(notificationQueryPort, firebaseNotificationSender);
    }

    @Test
    @DisplayName("완료 시각이 null이거나 구간 밖이면 발송하지 않는다")
    void skipsMissingOrChangedCompletionTime() {
        givenClaimedOrder();
        ReflectionTestUtils.setField(order, "completedAt", null);
        notifyReminder();
        order.completed(START.minusSeconds(1));
        notifyReminder();
        order.completed(END);
        notifyReminder();

        verifyNoInteractions(notificationQueryPort, firebaseNotificationSender);
    }

    @Test
    @DisplayName("토큰이 없으면 처리 종료하고 다음 호출에서도 다시 처리하지 않는다")
    void skipsMissingTokenWithoutRetry() {
        givenClaimedOrder();
        when(orderCommandPort.tryProcessReviewReminder(ORDER_ID, START, END)).thenReturn(true, false);

        notifyReminder();
        notifyReminder();

        verify(notificationQueryPort, times(1)).findWithAllByUserIdAndStoreIsNull(customer);
        verifyNoInteractions(firebaseNotificationSender);
    }

    @Test
    @DisplayName("토큰 행에 값이 없거나 공백이면 발송하지 않는다")
    void skipsEmptyToken() {
        givenClaimedOrder();
        when(notificationQueryPort.findWithAllByUserIdAndStoreIsNull(customer)).thenReturn(
                new FcmTokenDTO(1L, null, 10L, null, null),
                new FcmTokenDTO(1L, " ", 10L, null, null));

        notifyReminder();
        notifyReminder();

        verifyNoInteractions(firebaseNotificationSender);
    }

    @Test
    @DisplayName("발송 직전 리뷰 작성 이력이 확인되면 발송하지 않는다")
    void skipsReviewHistoryAfterClaim() {
        givenReadyToSend();
        when(reviewQueryPort.existsReviewHistoryByOrderId(ORDER_ID)).thenReturn(true);

        notifyReminder();

        verifyNoInteractions(firebaseNotificationSender);
    }

    @Test
    @DisplayName("상품이 없거나 여러 개인 예외 주문은 발송하지 않는다")
    void skipsAmbiguousOrderGoods() {
        givenReadyToSend();
        var orderGoods = order.getOrderGoodsList().get(0);
        order.getOrderGoodsList().clear();
        notifyReminder();
        order.getOrderGoodsList().add(orderGoods);
        order.getOrderGoodsList().add(orderGoods);
        notifyReminder();

        verifyNoInteractions(firebaseNotificationSender);
    }

    @Test
    @DisplayName("일시적인 FCM 실패는 전파하거나 재시도하지 않는다")
    void doesNotRetryTransientFcmFailure() throws Exception {
        givenReadyToSend();
        when(orderCommandPort.tryProcessReviewReminder(ORDER_ID, START, END)).thenReturn(true, false);
        FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
        when(failure.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNAVAILABLE);
        doThrow(failure).when(firebaseNotificationSender).send(any(), any(), any(), any());

        assertThatCode(this::notifyReminder).doesNotThrowAnyException();
        notifyReminder();

        verify(firebaseNotificationSender, times(1)).send(any(), any(), any(), any());
        verifyNoInteractions(notificationCommandPort);
    }

    @Test
    @DisplayName("UNREGISTERED 오류는 기존 처리로 무효 토큰을 삭제한다")
    void removesUnregisteredToken() throws Exception {
        givenReadyToSend();
        FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
        when(failure.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNREGISTERED);
        doThrow(failure).when(firebaseNotificationSender).send(any(), any(), any(), any());

        notifyReminder();

        verify(notificationCommandPort).removeToken(TOKEN.fcmTokenId());
    }

    @Test
    @DisplayName("Firebase 런타임 오류도 기록 후 종료한다")
    void handlesFirebaseRuntimeFailure() throws Exception {
        givenReadyToSend();
        doThrow(new IllegalStateException("Firebase not initialized"))
                .when(firebaseNotificationSender).send(any(), any(), any(), any());

        assertThatCode(this::notifyReminder).doesNotThrowAnyException();
        verify(firebaseNotificationSender, times(1)).send(any(), any(), any(), any());
    }

    private void givenClaimedOrder() {
        when(orderCommandPort.tryProcessReviewReminder(ORDER_ID, START, END)).thenReturn(true);
        when(orderQueryPort.findById(ORDER_ID)).thenReturn(order);
    }

    private void givenReadyToSend() {
        givenClaimedOrder();
        when(notificationQueryPort.findWithAllByUserIdAndStoreIsNull(customer)).thenReturn(TOKEN);
    }

    private void notifyReminder() {
        service.notifyReviewReminder(ORDER_ID, START, END);
    }
}
