package com.magambell.server.notification.app.service;

import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.notification.adapter.in.web.CheckStoreOpenServiceRequest;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.notification.app.port.in.request.DeleteStoreOpenFcmTokenServiceRequest;
import com.magambell.server.notification.app.port.in.request.NotifyReviewReplyRequest;
import com.magambell.server.notification.app.port.in.request.NotifyStoreOpenRequest;
import com.magambell.server.notification.app.port.in.request.SaveFcmTokenServiceRequest;
import com.magambell.server.notification.app.port.in.request.SaveStoreOpenFcmTokenServiceRequest;
import com.magambell.server.notification.app.port.out.NotificationCommandPort;
import com.magambell.server.notification.app.port.out.NotificationQueryPort;
import com.magambell.server.notification.app.port.out.dto.FcmTokenDTO;
import com.magambell.server.notification.domain.entity.FcmToken;
import com.magambell.server.notification.infra.FirebaseNotificationSender;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import com.magambell.server.order.app.port.out.OrderCommandPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.entity.OrderGoods;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.review.app.port.out.ReviewQueryPort;
import com.magambell.server.review.app.port.out.response.OwnerReviewCountDTO;
import com.magambell.server.store.app.port.out.StoreQueryPort;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;

@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Service
public class NotificationService implements NotificationUseCase {

    private static final String TYPE_KEY = "type";
    private static final String STORE_ID_KEY = "storeId";
    private static final String ORDER_TYPE = "ORDER";
    private static final String STORE_OPEN_TYPE = "STORE_OPEN";
    private static final String REVIEW_REMINDER_TYPE = "REVIEW_REMINDER";
    private static final String REVIEW_REMINDER_BODY = "%s 어떠셨어요? 리뷰를 남겨주세요";

    private static final String UNIFIED_NOTIFICATION_TITLE = "바이트픽";
    private static final String STORE_APPROVED_TITLE = "🎉 바이트픽 가입 심사 완료!";
    private static final String STORE_APPROVED_BODY = "지금 바로 바이트백 판매를 시작해보세요 ✅";
    private static final String NEW_SIGNUP_REVIEW_BODY = "새 가입 매장을 검토해주세요!";
    private static final String REVIEW_REPLY_TITLE = "💬답글이 달렸어요";
    private static final String REVIEW_REPLY_BODY = "%s에서 회원님의 리뷰에 답글을 남겼어요. 확인해보세요!";
    private static final String OWNER_REVIEW_SUMMARY_TITLE = "🔔새 리뷰가 도착했어요";
    private static final String OWNER_REVIEW_SUMMARY_BODY = "리뷰 %d개가 사장님을 기다리고 있어요! 답글로 마음을 전해보세요🍞";
    private static final ZoneId ASIA_SEOUL = ZoneId.of("Asia/Seoul");

    private final NotificationCommandPort notificationCommandPort;
    private final NotificationQueryPort notificationQueryPort;
    private final FirebaseNotificationSender firebaseNotificationSender;
    private final StoreQueryPort storeQueryPort;
    private final UserQueryPort userQueryPort;
    private final OrderQueryPort orderQueryPort;
    private final OrderCommandPort orderCommandPort;
    private final ReviewQueryPort reviewQueryPort;

    @Transactional
    @Override
    public void saveStoreOpenToken(final SaveStoreOpenFcmTokenServiceRequest request) {
        log.info("매장 오픈 알림 토큰 저장 시작 - storeId: {}, userId: {}", request.storeId(), request.userId());
        
        User user = userQueryPort.findById(request.userId());
        Store store = storeQueryPort.findById(request.storeId());

        if (notificationQueryPort.existsByUserAndStore(user, store)) {
            log.warn("매장 오픈 알림 중복 구독 시도 - storeId: {}, userId: {}", request.storeId(), request.userId());
            throw new DuplicateException(ErrorCode.DUPLICATE_NOTIFICATION_STORE);
        }

        FcmToken fcmToken = FcmToken.create(request.fcmToken(), user, store);
        notificationCommandPort.save(fcmToken);
        log.info("매장 오픈 알림 토큰 저장 완료 - storeId: {}, userId: {}, tokenId: {}", request.storeId(), request.userId(), fcmToken.getId());
    }

    @Transactional
    @Override
    public void deleteStoreOpenToken(final DeleteStoreOpenFcmTokenServiceRequest request) {
        User user = userQueryPort.findById(request.userId());

        long deletedByUserAndStore = notificationCommandPort.deleteByStoreIdAndUserId(request.storeId(), request.userId());

        long deletedByTokenAndStore = 0;
        FcmTokenDTO currentDeviceToken = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(user);
        if (currentDeviceToken != null && currentDeviceToken.token() != null
            && !currentDeviceToken.token().isBlank()) {
            deletedByTokenAndStore = notificationCommandPort.deleteByStoreIdAndToken(
                request.storeId(), currentDeviceToken.token());
        }

        log.info("매장 오픈 알림 구독 취소 처리 완료 - storeId: {}, userId: {}, deletedByUserAndStore: {}, deletedByTokenAndStore: {}",
            request.storeId(), request.userId(), deletedByUserAndStore, deletedByTokenAndStore);
    }

    @Override
    public boolean checkUserStoreOpen(final CheckStoreOpenServiceRequest request) {
        User user = userQueryPort.findById(request.userId());
        Store store = storeQueryPort.findById(request.storeId());

        return notificationQueryPort.existsByUserAndStore(user, store);
    }

    @Override
    public long getStoreOpenSubscriberCount(final Long storeId) {
        Store store = storeQueryPort.findById(storeId);
        return notificationQueryPort.countStoreOpenSubscribers(store);
    }

    @Transactional
    @Override
    public void saveToken(final SaveFcmTokenServiceRequest request) {
        User user = userQueryPort.findById(request.userId());

        try {
            notificationCommandPort.deleteUserAndStoreIsNull(user);
        } catch (Exception e) {
            log.warn("FCM 토큰 삭제 중 동시성 에러 (무시) - userId: {}", request.userId());
        }
        notificationCommandPort.save(FcmToken.create(request.fcmToken(), user));
    }

    @Override
    public void notifyApproveOrder(final User user, final LocalDateTime pickupTime) {
        FcmTokenDTO token = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(user);
        if (token != null) {
            String message = "주문이 수락됐어요. " + pickupTime.toLocalTime() + "에 바이트백을 픽업 해주세요!";
            send(message, token, Map.of(TYPE_KEY, ORDER_TYPE));
        }
    }

    @Override
    public void notifyRejectOrder(final User user) {
        FcmTokenDTO token = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(user);
        if (token != null) {
            String message = "주문이 거절됐어요.";
            send(message, token, Map.of(TYPE_KEY, ORDER_TYPE));
        }
    }

    @Override
    public void notifyPaidOrder(final Set<User> orderStoreOwnerList) {
        List<Long> ownerList = orderStoreOwnerList.stream()
                .map(User::getId).toList();
        log.info("주문 완료 알림 전송 시작 - 사장님 수: {}, ownerIds: {}", ownerList.size(), ownerList);

        List<FcmTokenDTO> tokens = notificationQueryPort.findWithAllByOwnerIdsAndStoreIsNull(ownerList);
        log.info("주문 완료 알림 FCM 토큰 조회 완료 - 토큰 수: {}", tokens.size());
        tokens.forEach(token -> {
            log.info("주문 완료 알림 전송 - ownerId: {}, message: 새 주문이 들어왔어요!", token.userId());
            send("새 주문이 들어왔어요!", token, Map.of(TYPE_KEY, ORDER_TYPE));
        });
        log.info("주문 완료 알림 전송 완료 - 총 {}명", tokens.size());
    }

    @Override
    public void testSendToken(final Long userId) {
        List<FcmToken> tokens = notificationQueryPort.findByUserId(userId);
        tokens.forEach(token -> send("FCM 테스트",
                new FcmTokenDTO(token.getId(), token.getToken(), token.getUser().getId(), "", "")));
    }


    @Override
    public void notifyStoreOpen(final NotifyStoreOpenRequest request) {
        List<FcmTokenDTO> tokens = notificationQueryPort.findWithAllByStoreId(request.store());
        log.info("오픈 알림 대상 사용자 수: {} - storeId: {}", tokens.size(), request.store().getId());

        tokens.forEach(token -> {
            String nickname = token.nickName();
            String storeName = token.storeName();
            String message = nickname + "님이 기다리던 " + storeName + "의 바이트백 판매가 시작됐어요!";
            log.info("오픈 알림 전송 - userId: {}, message: {}", token.userId(), message);

            send(message, token, Map.of(
                    TYPE_KEY, STORE_OPEN_TYPE,
                    STORE_ID_KEY, String.valueOf(request.store().getId())
            ));
        });
        log.info("오픈 알림 전송 완료 - 총 {}명", tokens.size());
    }

    @Transactional
    @Override
    public void notifyPickup(final LocalDateTime pickupTime) {
        List<Order> orders = orderQueryPort.findOrdersToNotifyByPickupTime(pickupTime);

        Set<User> customers = orders.stream()
                .map(Order::getUser)
                .collect(Collectors.toSet());

        Set<User> owners = orders.stream()
                .flatMap(order -> order.getOrderStoreOwner().stream())
                .collect(Collectors.toSet());

        List<FcmTokenDTO> customerTokens = notificationQueryPort.findByUsers(customers);
        List<FcmTokenDTO> ownerTokens = notificationQueryPort.findByUsers(owners);

        Map<Long, FcmTokenDTO> tokenByUserId = Stream.concat(customerTokens.stream(), ownerTokens.stream())
                .collect(Collectors.toMap(
                        FcmTokenDTO::userId,
                        Function.identity(),
                        (t1, t2) -> t1
                ));

        orders.forEach(order -> {
            User customer = order.getUser();
            FcmTokenDTO customerToken = tokenByUserId.get(customer.getId());

            if (customerToken != null) {
                String storeNames = order.getOrderGoodsList().stream()
                        .map(og -> og.getGoods().getStore().getName())
                        .distinct()
                        .collect(Collectors.joining(", ")); // 여러 매장이라면 쉼표로

                String message = storeNames + "에서 바이트백을 픽업해주세요!";
                send(message, customerToken, Map.of(TYPE_KEY, ORDER_TYPE));
            }

            order.getOrderStoreOwner().forEach(owner -> {
                FcmTokenDTO ownerToken = tokenByUserId.get(owner.getId());
                if (ownerToken != null) {
                    Set<String> storesOwnedByThisOwner = order.getOrderGoodsList().stream()
                            .map(OrderGoods::getGoods)
                            .filter(goods -> goods.getStore().getUser().equals(owner))
                            .map(goods -> goods.getStore().getName())
                            .collect(Collectors.toSet());

                    storesOwnedByThisOwner.forEach(storeName -> {
                        String message = storeName + "의 픽업 가능 시간이 시작되었습니다.";
                        send(message, ownerToken, Map.of(TYPE_KEY, ORDER_TYPE));
                    });
                }
            });

            order.markPickupNotificationSent();
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true)
    @Override
    public void notifyReviewReminder(final Long orderId, final LocalDateTime startInclusive,
                                     final LocalDateTime endExclusive) {
        if (!orderCommandPort.tryProcessReviewReminder(orderId, startInclusive, endExclusive)) {
            return;
        }

        // 처리 상태 커밋 이후 새 영속성 컨텍스트에서 조회한다. 호출자의 기존 주문 객체를 사용하지 않는다.
        Order order = orderQueryPort.findById(orderId);
        User customer = order.getUser();
        if (order.getOrderStatus() != OrderStatus.COMPLETED
                || customer.getUserRole() != UserRole.CUSTOMER
                || customer.getUserStatus() != UserStatus.ACTIVE
                || order.getCompletedAt() == null
                || order.getCompletedAt().isBefore(startInclusive)
                || !order.getCompletedAt().isBefore(endExclusive)) {
            log.info("리뷰 리마인드 대상 조건 변경으로 건너뜀 - orderId: {}", orderId);
            return;
        }

        FcmTokenDTO token = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(customer);
        if (token == null || token.token() == null || token.token().isBlank()) {
            log.info("리뷰 리마인드 대상 토큰 없음 - orderId: {}", orderId);
            return;
        }

        List<OrderGoods> orderGoodsList = order.getOrderGoodsList();
        // 현재 주문 생성은 상품 1개만 지원한다. 잘못된 리뷰 화면으로 안내하지 않도록 예외 데이터는 제외한다.
        if (orderGoodsList.size() != 1) {
            log.warn("리뷰 리마인드 주문 상품 수 확인 필요 - orderId: {}, count: {}", orderId, orderGoodsList.size());
            return;
        }
        OrderGoods orderGoods = orderGoodsList.get(0);
        Store store = orderGoods.getGoods().getStore();
        Map<String, String> data = Map.of(
                TYPE_KEY, REVIEW_REMINDER_TYPE,
                "orderId", String.valueOf(orderId),
                "orderGoodsId", String.valueOf(orderGoods.getId()),
                STORE_ID_KEY, String.valueOf(store.getId())
        );
        // READ_COMMITTED로 최신 커밋된 작성 이력을 확인하며, 삭제된 리뷰도 제외한다.
        if (reviewQueryPort.existsReviewHistoryByOrderId(orderId)) {
            log.info("리뷰 작성 이력으로 리마인드 건너뜀 - orderId: {}", orderId);
            return;
        }

        try {
            send(REVIEW_REMINDER_BODY.formatted(store.getName()), token, data);
        } catch (RuntimeException e) {
            // Firebase 설정 오류 등도 기록하고 종료한다. 이미 확정한 처리 상태는 되돌리지 않는다.
            log.error("리뷰 리마인드 발송 실패 - orderId: {}", orderId, e);
        }
    }

    @Override
    public void notifyNewSignupStoreReview(final UserRole userRole) {
        if (userRole != UserRole.OWNER) {
            return;
        }

        List<Long> adminUserIds = userQueryPort.findActiveUserIdsByRole(UserRole.ADMIN);
        if (adminUserIds.isEmpty()) {
            log.info("신규 매장 가입 검토 알림 대상 관리자 없음");
            return;
        }

        List<FcmTokenDTO> tokens = notificationQueryPort.findWithAllByOwnerIdsAndStoreIsNull(adminUserIds);
        log.info("신규 매장 가입 검토 알림 전송 시작 - 관리자 수: {}, 토큰 수: {}", adminUserIds.size(), tokens.size());

        tokens.forEach(token -> send(UNIFIED_NOTIFICATION_TITLE, NEW_SIGNUP_REVIEW_BODY, token));
    }

    @Override
    public void notifyStoreApproved(final User user) {
        FcmTokenDTO token = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(user);
        if (token == null) {
            log.info("매장 승인 완료 알림 대상 토큰 없음 - userId: {}", user.getId());
            return;
        }

        send(STORE_APPROVED_TITLE, STORE_APPROVED_BODY, token);
    }

    @Override
    public void notifyReviewReply(final NotifyReviewReplyRequest request) {
        User reviewAuthor = request.reviewAuthor();
        FcmTokenDTO token = notificationQueryPort.findWithAllByUserIdAndStoreIsNull(reviewAuthor);
        if (token == null) {
            log.info("리뷰 답글 알림 대상 토큰 없음 - userId: {}, storeId: {}",
                    reviewAuthor.getId(), request.store().getId());
            return;
        }

        String message = REVIEW_REPLY_BODY.formatted(request.store().getName());
        send(REVIEW_REPLY_TITLE, message, token);
    }

    @Override
    public void notifyDailyOwnerReviewSummary() {
        notifyDailyOwnerReviewSummary(LocalDate.now(ASIA_SEOUL));
    }

    void notifyDailyOwnerReviewSummary(final LocalDate today) {
        LocalDateTime startAt = today.minusDays(1).atStartOfDay();
        LocalDateTime endAt = today.atStartOfDay();
        List<OwnerReviewCountDTO> reviewCounts = reviewQueryPort.getOwnerReviewCounts(startAt, endAt);

        if (reviewCounts.isEmpty()) {
            log.info("사장님 리뷰 묶음 알림 대상 없음 - startAt: {}, endAt: {}", startAt, endAt);
            return;
        }

        Map<Long, Long> reviewCountByOwnerId = reviewCounts.stream()
                .filter(reviewCount -> reviewCount.reviewCount() != null && reviewCount.reviewCount() > 0)
                .collect(Collectors.toMap(
                        OwnerReviewCountDTO::ownerId,
                        OwnerReviewCountDTO::reviewCount,
                        Long::sum
                ));
        if (reviewCountByOwnerId.isEmpty()) {
            log.info("사장님 리뷰 묶음 알림 대상 없음 - startAt: {}, endAt: {}", startAt, endAt);
            return;
        }

        List<Long> ownerIds = reviewCountByOwnerId.keySet().stream().toList();
        Map<Long, FcmTokenDTO> tokenByOwnerId = notificationQueryPort
                .findWithAllByOwnerIdsAndStoreIsNull(ownerIds)
                .stream()
                .collect(Collectors.toMap(
                        FcmTokenDTO::userId,
                        Function.identity(),
                        (first, second) -> first
                ));

        reviewCountByOwnerId.forEach((ownerId, reviewCount) -> {
            FcmTokenDTO token = tokenByOwnerId.get(ownerId);
            if (token == null) {
                log.info("사장님 리뷰 묶음 알림 대상 토큰 없음 - ownerId: {}, reviewCount: {}",
                        ownerId, reviewCount);
                return;
            }

            String message = OWNER_REVIEW_SUMMARY_BODY.formatted(reviewCount);
            log.info("사장님 리뷰 묶음 알림 전송 - ownerId: {}, reviewCount: {}",
                    ownerId, reviewCount);
            send(OWNER_REVIEW_SUMMARY_TITLE, message, token);
        });
    }

    private void send(final String message, final FcmTokenDTO token) {
        send(UNIFIED_NOTIFICATION_TITLE, message, token, Map.of());
    }

    private void send(final String title, final String message, final FcmTokenDTO token) {
        send(title, message, token, Map.of());
    }

    private void send(final String message, final FcmTokenDTO token, final Map<String, String> data) {
        send(UNIFIED_NOTIFICATION_TITLE, message, token, data);
    }

    private void send(final String title, final String message, final FcmTokenDTO token,
            final Map<String, String> data) {
        try {
            firebaseNotificationSender.send(token.token(), title, message, data);
        } catch (FirebaseMessagingException e) {
            fcmFail(e, token);
        }
    }

    private void fcmFail(final FirebaseMessagingException e, final FcmTokenDTO token) {
        MessagingErrorCode errorCode = e.getMessagingErrorCode();
        log.warn("FCM 알림 전송 실패. tokenId={}, errorCode={}, reason={}",
                token.fcmTokenId(), errorCode, e.getMessage());

        if (errorCode != MessagingErrorCode.UNREGISTERED) {
            return;
        }

        try {
            notificationCommandPort.removeToken(token.fcmTokenId());
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException | org.hibernate.StaleObjectStateException ex) {
            // 다른 스레드가 이미 삭제한 경우 - 정상 동작으로 간주
            log.debug("FCM 토큰이 다른 트랜잭션에서 이미 삭제됨. tokenId={}", token.fcmTokenId());
        } catch (Exception ex) {
            // 기타 예외는 로그만 남기고 계속 진행
            log.warn("FCM 토큰 삭제 실패 (무시). tokenId={}, error={}", token.fcmTokenId(), ex.getMessage());
        }
    }
}
