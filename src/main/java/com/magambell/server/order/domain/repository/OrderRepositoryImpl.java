package com.magambell.server.order.domain.repository;

import static com.magambell.server.goods.domain.entity.QGoods.goods;
import static com.magambell.server.order.domain.entity.QOrder.order;
import static com.magambell.server.order.domain.entity.QOrderGoods.orderGoods;
import static com.magambell.server.payment.domain.entity.QPayment.payment;
import static com.magambell.server.payment.domain.entity.QPaymentRefund.paymentRefund;
import static com.magambell.server.review.domain.entity.QReview.review;
import static com.magambell.server.store.domain.entity.QStore.store;
import static com.magambell.server.store.domain.entity.QStoreImage.storeImage;
import static com.magambell.server.user.domain.entity.QUser.user;
import static com.querydsl.core.group.GroupBy.groupBy;
import static com.querydsl.core.group.GroupBy.list;
import static com.querydsl.core.group.GroupBy.set;

import com.magambell.server.order.app.port.out.response.OrderDetailDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.entity.OrderGoods;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.order.domain.enums.PickupNotificationStatus;
import com.magambell.server.order.domain.enums.ReviewReminderStatus;
import com.magambell.server.payment.domain.enums.RefundStatus;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import com.magambell.server.user.domain.entity.QUser;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class OrderRepositoryImpl implements OrderRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<Long> findReviewReminderOrderIds(final LocalDateTime startInclusive,
                                                final LocalDateTime endExclusive, final int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return queryFactory.select(order.id)
                .from(order)
                .where(reviewReminderEligible(startInclusive, endExclusive))
                .orderBy(order.completedAt.asc(), order.id.asc())
                .limit(limit)
                .fetch();
    }

    @Override
    public List<Long> findReviewReminderOrderIdsAfter(final LocalDateTime startInclusive,
                                                     final LocalDateTime endExclusive,
                                                     final Long afterOrderId, final int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return queryFactory.select(order.id)
                .from(order)
                .where(reviewReminderEligible(startInclusive, endExclusive),
                        afterOrderId == null ? null : order.id.gt(afterOrderId))
                .orderBy(order.id.asc())
                .limit(limit)
                .fetch();
    }

    @Override
    public long processReviewReminderIfEligible(final Long orderId, final LocalDateTime startInclusive,
                                                final LocalDateTime endExclusive) {
        return queryFactory.update(order)
                .set(order.reviewReminderStatus, ReviewReminderStatus.PROCESSED)
                .where(order.id.eq(orderId), reviewReminderEligible(startInclusive, endExclusive))
                .execute();
    }

    private BooleanExpression reviewReminderEligible(final LocalDateTime startInclusive,
                                                     final LocalDateTime endExclusive) {
        return order.orderStatus.eq(OrderStatus.COMPLETED)
                .and(order.reviewReminderStatus.eq(ReviewReminderStatus.NOT_PROCESSED))
                .and(order.completedAt.goe(startInclusive))
                .and(order.completedAt.lt(endExclusive))
                .and(JPAExpressions.selectOne().from(user)
                        .where(user.id.eq(order.user.id),
                                user.userRole.eq(UserRole.CUSTOMER),
                                user.userStatus.eq(UserStatus.ACTIVE))
                        .exists())
                // 리뷰 삭제 여부나 작성자에 관계없이 해당 주문의 작성 이력이 있으면 제외한다.
                .and(JPAExpressions.selectOne().from(review)
                        .innerJoin(review.orderGoods, orderGoods)
                        .where(orderGoods.order.id.eq(order.id))
                        .notExists());
    }

    @Override
    public List<OrderListDTO> getOrderList(final Pageable pageable, final Long userId) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneOffset.UTC);

        // 상태 기반 우선순위
        NumberExpression<Integer> statusOrder = new CaseBuilder()
                .when(order.orderStatus.eq(OrderStatus.ACCEPTED)).then(1)
                .when(order.orderStatus.eq(OrderStatus.PAID)).then(2)
                .otherwise(3);

        // ACCEPTED 중 pickupTime 지나간 것 우선
        NumberExpression<Integer> acceptedPickupPriority = new CaseBuilder()
                .when(order.orderStatus.eq(OrderStatus.ACCEPTED)
                        .and(order.pickupTime.before(now)))
                .then(1)
                .otherwise(2);

        // 연관 데이터의 개수와 관계없이 주문 단위로 페이지를 확정한다.
        List<Long> orderIds = queryFactory
                .select(order.id)
                .from(order)
                .innerJoin(user).on(user.id.eq(order.user.id))
                .where(
                        user.userStatus.eq(UserStatus.ACTIVE),
                        user.id.eq(userId),
                        order.orderStatus.notIn(OrderStatus.PENDING, OrderStatus.FAILED),
                        isNotCanceledWithoutPayment(),
                        JPAExpressions.selectOne()
                                .from(orderGoods)
                                .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id))
                                .innerJoin(store).on(store.id.eq(goods.store.id))
                                .where(orderGoods.order.id.eq(order.id))
                                .exists()
                )
                .orderBy(statusOrder.asc(), acceptedPickupPriority.asc(),
                        order.createdAt.desc(), order.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        if (orderIds.isEmpty()) {
            return List.of();
        }

        Map<Long, OrderListDTO> ordersById = queryFactory
                .select(order, orderGoods, goods, store, storeImage, user, review, payment)
                .from(order)
                .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id))
                .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id))
                .innerJoin(store).on(store.id.eq(goods.store.id))
                .leftJoin(payment).on(payment.order.id.eq(order.id))
                .leftJoin(storeImage).on(storeImage.store.id.eq(store.id))
                .leftJoin(review).on(review.orderGoods.id.eq(orderGoods.id))
                .innerJoin(user).on(user.id.eq(order.user.id))
                .where(order.id.in(orderIds))
                .transform(
                        groupBy(order.id)
                                .as(
                                        Projections.constructor(OrderListDTO.class,
                                                order.id,
                                                order.orderStatus,
                                                order.createdAt,
                                                order.completedAt,
                                                order.memo,
                                                store.id,
                                                store.name,
                                                set(storeImage.name),
                                                list(Projections.constructor(OrderListDTO.OrderGoodsInfo.class,
                                                        orderGoods.id,
                                                        goods.name,
                                                        orderGoods.quantity,
                                                        orderGoods.salePrice
                                                )),
                                                set(review.id),
                                                payment.payType,
                                                payment.easyPayProvider,
                                                store.latitude,
                                                store.longitude,
                                                order.pickupTime,
                                                store.address,
                                                goods.discount,
                                                review.id.isNotNull(),
                                                order.totalPrice,
                                                order.couponDiscountAmount,
                                                paymentAmount()
                                        )
                                )
                );

        return orderIds.stream()
                .filter(ordersById::containsKey)
                .map(ordersById::get)
                .map(this::deduplicateOrderGoods)
                .toList();
    }

    private OrderListDTO deduplicateOrderGoods(final OrderListDTO dto) {
        Map<Long, OrderListDTO.OrderGoodsInfo> goodsById = new LinkedHashMap<>();
        dto.goodsList().forEach(item -> goodsById.putIfAbsent(item.orderGoodsId(), item));

        return new OrderListDTO(
                dto.orderId(), dto.orderStatus(), dto.createdAt(), dto.completedAt(), dto.memo(),
                dto.storeId(), dto.storeName(), dto.imageUrls(), List.copyOf(goodsById.values()),
                dto.reviewIds(), dto.payType(), dto.easyPayProvider(), dto.latitude(), dto.longitude(),
                dto.pickupTime(), dto.address(), dto.discount(), dto.isReviewWritten(),
                dto.totalPrice(), dto.couponDiscountAmount(), dto.paymentAmount()
        );
    }

    @Override
    public Optional<OrderDetailDTO> getOrderDetail(final Long orderId, final Long userId) {
        return Optional.ofNullable(
                queryFactory
                        .select(Projections.constructor(
                                OrderDetailDTO.class,
                                order.id,
                                orderGoods.id,
                                order.orderStatus,
                                store.name,
                                store.address,
                                storeImage.name.min(),
                                orderGoods.quantity,
                                order.totalPrice,
                                order.pickupTime,
                                order.memo,
                                order.createdAt,
                                store.id,
                                review.id.min(),
                                payment.payType,
                                payment.easyPayProvider,
                                order.couponDiscountAmount,
                                paymentAmount(),
                                paymentRefund.refundedAmount,
                                paymentRefund.status
                        ))
                        .from(order)
                        .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id))
                        .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id))
                        .innerJoin(store).on(store.id.eq(goods.store.id))
                        .leftJoin(storeImage).on(storeImage.store.id.eq(store.id))
                        .innerJoin(payment).on(payment.order.id.eq(order.id))
                        .leftJoin(paymentRefund).on(paymentRefund.merchantUid.eq(payment.merchantUid))
                        .leftJoin(review).on(review.orderGoods.id.eq(orderGoods.id))
                        .where(
                                order.id.eq(orderId),
                                order.user.id.eq(userId),
                                order.user.userStatus.eq(UserStatus.ACTIVE)
                        )
                        .groupBy(order.id)
                        .fetchOne()
        );
    }

    @Override
    public List<OrderStoreListDTO> getOrderStoreList(final Pageable pageable, final Long userId,
                                                     final OrderStatus orderStatus) {
        QUser owner = new QUser("owner");
        QUser customer = new QUser("customer");

        BooleanBuilder where = new BooleanBuilder();
        where.and(owner.id.eq(userId))
                .and(owner.userRole.eq(UserRole.OWNER))
                .and(owner.userStatus.eq(UserStatus.ACTIVE))
                .and(buildOrderStatusCondition(orderStatus))
                .and(isNotCanceledWithoutPayment());

        return queryFactory
                .select(order, orderGoods, goods, store, customer)
                .from(owner)
                .innerJoin(store).on(store.user.id.eq(owner.id))
                .innerJoin(goods).on(goods.store.id.eq(store.id))
                .innerJoin(orderGoods).on(orderGoods.goods.id.eq(goods.id))
                .innerJoin(order).on(order.id.eq(orderGoods.order.id))
                .innerJoin(customer).on(customer.id.eq(order.user.id))
                .where(where)
                .orderBy(order.createdAt.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .transform(
                        groupBy(order.id)
                                .list(
                                        Projections.constructor(
                                                OrderStoreListDTO.class,
                                                order.id,
                                                order.orderStatus,
                                                order.createdAt,
                                                order.pickupTime,
                                                order.memo,
                                                orderGoods.quantity,
                                                order.totalPrice,
                                                customer.phoneNumber,
                                                goods.name,
                                                order.couponDiscountAmount,
                                                paymentAmount(),
                                                order.platformDiscountAmount,
                                                order.storeDiscountAmount
                                        )
                                )
                );
    }

    @Override
    public Optional<Order> findOwnerWithAllById(final Long orderId) {
        return Optional.ofNullable(
                queryFactory
                        .selectFrom(order)
                        .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id)).fetchJoin()
                        .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id)).fetchJoin()
                        .innerJoin(store).on(store.id.eq(goods.store.id)).fetchJoin()
                        .innerJoin(payment).on(payment.order.id.eq(order.id)).fetchJoin()
                        .innerJoin(user).on(user.id.eq(store.user.id)).fetchJoin()
                        .where(
                                order.id.eq(orderId)
                                        .and(user.userRole.eq(UserRole.OWNER))
                                        .and(user.userStatus.eq(UserStatus.ACTIVE))
                                        .and(store.approved.eq(Approved.APPROVED))
                        )
                        .fetchOne()
        );
    }

    @Override
    public Optional<Order> findWithAllById(final Long orderId) {
        return Optional.ofNullable(
                queryFactory
                        .selectFrom(order)
                        .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id)).fetchJoin()
                        .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id)).fetchJoin()
                        .innerJoin(store).on(store.id.eq(goods.store.id)).fetchJoin()
                        .leftJoin(payment).on(payment.order.id.eq(order.id)).fetchJoin()
                        .innerJoin(user).on(user.id.eq(order.user.id)).fetchJoin()
                        .where(
                                order.id.eq(orderId)
                                        .and(user.userRole.eq(UserRole.CUSTOMER))
                                        .and(user.userStatus.eq(UserStatus.ACTIVE))
                                        .and(store.approved.eq(Approved.APPROVED))
                        )
                        .fetchOne()
        );
    }

    @Override
    public Optional<OrderGoods> findOrderGoodsWithOrderById(final Long orderGoodsId) {
        return Optional.ofNullable(
                queryFactory.selectFrom(orderGoods)
                        .innerJoin(order).on(order.id.eq(orderGoods.order.id)).fetchJoin()
                        .where(orderGoods.id.eq(orderGoodsId))
                        .fetchOne()
        );
    }

    @Override
    public List<Order> findOrdersToNotifyByPickupTime(final LocalDateTime pickupTime) {
        QUser owner = new QUser("owner");
        QUser customer = new QUser("customer");
        return queryFactory
                .selectFrom(order)
                .distinct()
                .innerJoin(customer).on(customer.id.eq(order.user.id)).fetchJoin()
                .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id)).fetchJoin()
                .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id)).fetchJoin()
                .innerJoin(store).on(store.id.eq(goods.store.id)).fetchJoin()
                .innerJoin(owner).on(owner.id.eq(store.user.id)).fetchJoin()
                .where(
                        order.orderStatus.eq(OrderStatus.ACCEPTED),
                        order.pickupTime.eq(pickupTime),
                        order.pickupNotificationStatus.eq(PickupNotificationStatus.NOT_SENT),
                        customer.userStatus.eq(UserStatus.ACTIVE),
                        owner.userStatus.eq(UserStatus.ACTIVE)
                )
                .fetch();
    }

    @Override
    public List<Order> findByPaidProcessedOrders(final LocalDateTime pickupTime, final LocalDateTime createdAtCutOff) {
        return queryFactory
                .selectFrom(order)
                .distinct()
                .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id)).fetchJoin()
                .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id)).fetchJoin()
                .innerJoin(store).on(store.id.eq(goods.store.id)).fetchJoin()
                .innerJoin(payment).on(payment.order.id.eq(order.id)).fetchJoin()
                .where(
                        order.orderStatus.eq(OrderStatus.PAID),
                        goods.startTime.eq(pickupTime),
                        order.pickupTime.eq(pickupTime),
                        order.createdAt.loe(createdAtCutOff)
                )
                .fetch();
    }

    @Override
    public List<Order> findByAutoRejectProcessedOrders(final LocalDateTime minusMinutes,
                                                       final LocalDateTime pickupTime) {
        return queryFactory
                .selectFrom(order)
                .distinct()
                .innerJoin(orderGoods).on(orderGoods.order.id.eq(order.id)).fetchJoin()
                .innerJoin(goods).on(goods.id.eq(orderGoods.goods.id)).fetchJoin()
                .innerJoin(store).on(store.id.eq(goods.store.id)).fetchJoin()
                .innerJoin(payment).on(payment.order.id.eq(order.id)).fetchJoin()
                .where(
                        order.orderStatus.eq(OrderStatus.PAID),
                        goods.startTime.lt(pickupTime),
                        order.createdAt.loe(minusMinutes)
                )
                .fetch();
    }

    // 쿠폰 도입 전 주문은 결제 금액 컬럼이 null이며, 할인이 없었으므로 주문 금액과 같다.
    private NumberExpression<Integer> paymentAmount() {
        return order.paymentAmount.coalesce(order.totalPrice);
    }

    /**
     * 결제하지 않고 취소한 주문은 목록에서 제외한다.
     * 취소 후 늦게 결제된 주문은 paidAt이 없어도 환불이 진행 중이거나 완료됐으면 노출한다.
     */
    private BooleanExpression isNotCanceledWithoutPayment() {
        BooleanExpression hasRefund = JPAExpressions.selectOne()
                .from(paymentRefund)
                .where(
                        paymentRefund.merchantUid.eq(payment.merchantUid),
                        paymentRefund.status.ne(RefundStatus.CONFIRMED).or(paymentRefund.refundedAmount.gt(0))
                )
                .exists();

        return order.orderStatus.ne(OrderStatus.CANCELED)
                .or(JPAExpressions.selectOne()
                        .from(payment)
                        .where(payment.order.id.eq(order.id), payment.paidAt.isNull(), hasRefund.not())
                        .notExists());
    }

    private BooleanBuilder buildOrderStatusCondition(OrderStatus orderStatus) {
        BooleanBuilder builder = new BooleanBuilder();

        if (orderStatus != null) {
            return builder.and(order.orderStatus.eq(orderStatus));
        }

        return builder.and(order.orderStatus.notIn(
                OrderStatus.PENDING,
                OrderStatus.FAILED
        ));
    }
}
