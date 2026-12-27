package com.magambell.server.payment.domain.repository;

import static com.magambell.server.goods.domain.entity.QGoods.goods;
import static com.magambell.server.order.domain.entity.QOrder.order;
import static com.magambell.server.order.domain.entity.QOrderGoods.orderGoods;
import static com.magambell.server.payment.domain.entity.QPayment.payment;
import static com.magambell.server.payment.domain.enums.PaymentStatus.PAID;
import static com.magambell.server.stock.domain.entity.QStock.stock;
import static com.magambell.server.store.domain.entity.QStore.store;
import static com.magambell.server.user.domain.entity.QUser.user;

import com.magambell.server.payment.app.port.out.response.SalesAmountDetailDTO;
import com.magambell.server.payment.app.port.out.response.StoreSalesSummaryDTO;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.entity.QPaymentRefund;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.domain.enums.RefundStatus;
import com.magambell.server.coupon.domain.entity.QMemberCoupon;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.payment.app.port.out.response.PaymentReconciliationTargetDTO;
import com.querydsl.core.types.Projections;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.DateTimeExpression;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class PaymentRepositoryImpl implements PaymentRepositoryCustom {

    private static final List<OrderStatus> SALES_ORDER_STATUSES =
            List.of(OrderStatus.PAID, OrderStatus.ACCEPTED, OrderStatus.COMPLETED);

    private final JPAQueryFactory queryFactory;
    private final EntityManager entityManager;

    @Override
    public List<PaymentReconciliationTargetDTO> findReconciliationTargets(LocalDateTime pendingBefore,
                                                                         LocalDateTime retryBefore,
                                                                         LocalDateTime latePaymentAfter,
                                                                         Long afterPaymentId, int limit) {
        var refund = QPaymentRefund.paymentRefund;
        var coupon = QMemberCoupon.memberCoupon;
        var unresolvedRefund = JPAExpressions.selectOne().from(refund)
                .where(refund.merchantUid.eq(payment.merchantUid), refund.modifiedAt.loe(retryBefore),
                        refund.status.ne(RefundStatus.CONFIRMED).or(payment.paymentStatus.ne(PaymentStatus.CANCELLED)))
                .exists();
        var couponMismatch = coupon.reservedOrderId.eq(order.id).and(
                coupon.status.eq(MemberCouponStatus.RESERVED)
                        .and(payment.paymentStatus.in(PaymentStatus.PAID, PaymentStatus.FAILED, PaymentStatus.CANCELLED))
                        .or(coupon.status.eq(MemberCouponStatus.USED)
                                .and(payment.paymentStatus.eq(PaymentStatus.CANCELLED))))
                .and(payment.modifiedAt.loe(retryBefore));
        // 미결제로 종료한 주문은 성공 알림이 누락될 수 있어, 주문 후 일정 시간까지만 늦은 결제를 확인한다.
        var possibleLatePayment = payment.paymentStatus.in(PaymentStatus.FAILED, PaymentStatus.CANCELLED)
                .and(payment.createdAt.goe(latePaymentAfter)).and(payment.modifiedAt.loe(retryBefore))
                .and(payment.paidAt.isNull())
                .and(JPAExpressions.selectOne().from(refund)
                        .where(refund.merchantUid.eq(payment.merchantUid), refund.refundedAmount.gt(0)).notExists());
        var conditions = new BooleanBuilder(payment.paymentStatus.eq(PaymentStatus.READY)
                .and(payment.createdAt.loe(pendingBefore)).or(unresolvedRefund).or(couponMismatch)
                .or(possibleLatePayment));
        if (afterPaymentId != null) {
            conditions.and(payment.id.gt(afterPaymentId));
        }
        return queryFactory.select(Projections.constructor(PaymentReconciliationTargetDTO.class,
                        payment.id, payment.merchantUid))
                .from(payment).join(payment.order, order).leftJoin(order.memberCoupon, coupon)
                .where(conditions).orderBy(payment.id.asc()).limit(limit).fetch();
    }

    @Override
    public Optional<Payment> findByMerchantUidWithLockAndRelations(final String merchantUid) {
        Payment lockedPayment = queryFactory.selectFrom(payment)
                .where(payment.merchantUid.eq(merchantUid))
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .fetchOne();

        if (lockedPayment == null) {
            return Optional.empty();
        }
        // 호출자가 먼저 읽었던 결제도 잠금 획득 시점의 상태로 갱신한다.
        entityManager.refresh(lockedPayment, LockModeType.PESSIMISTIC_WRITE);

        queryFactory.selectFrom(payment)
                .join(payment.order, order).fetchJoin()
                .join(order.orderGoodsList, orderGoods).fetchJoin()
                .join(orderGoods.goods, goods).fetchJoin()
                .join(goods.stock, stock).fetchJoin()
                .join(goods.store, store).fetchJoin()
                .join(store.user, user).fetchJoin()
                .where(payment.merchantUid.eq(merchantUid))
                .fetchOne();

        entityManager.refresh(lockedPayment.getOrder(), LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(lockedPayment);
    }

    @Override
    public StoreSalesSummaryDTO getStoreSalesSummary(final Long storeId, final LocalDateTime monthStartAt,
                                                     final LocalDateTime calculatedAt) {
        NumberExpression<Long> amountSum = payment.amount.castToNum(Long.class).sum();
        NumberExpression<Long> orderAmountSum = order.totalPrice.castToNum(Long.class).sum();
        NumberExpression<Long> discountSum = order.couponDiscountAmount.castToNum(Long.class).sum();
        NumberExpression<Long> platformSum = order.platformDiscountAmount.castToNum(Long.class).sum();
        NumberExpression<Long> storeSum = order.storeDiscountAmount.castToNum(Long.class).sum();
        NumberExpression<Long> orderCount = payment.id.count();
        DateTimeExpression<LocalDateTime> firstSoldAt = payment.paidAt.min();

        Tuple totalResult = queryFactory
                .select(
                        amountSum,
                        orderCount,
                        firstSoldAt,
                        orderAmountSum, discountSum, platformSum, storeSum
                )
                .from(payment)
                .join(payment.order, order)
                .where(salesConditions(storeId, calculatedAt))
                .fetchOne();

        Tuple monthlyResult = queryFactory
                .select(amountSum, orderCount, orderAmountSum, discountSum, platformSum, storeSum)
                .from(payment)
                .join(payment.order, order)
                .where(
                        salesConditions(storeId, calculatedAt),
                        payment.paidAt.goe(monthStartAt)
                )
                .fetchOne();

        if (totalResult == null || monthlyResult == null) {
            return emptySalesSummary();
        }

        return new StoreSalesSummaryDTO(
                valueOrZero(totalResult.get(amountSum)),
                valueOrZero(totalResult.get(orderCount)),
                valueOrZero(monthlyResult.get(amountSum)),
                valueOrZero(monthlyResult.get(orderCount)),
                totalResult.get(firstSoldAt),
                new SalesAmountDetailDTO(valueOrZero(totalResult.get(orderAmountSum)), valueOrZero(totalResult.get(discountSum)),
                        valueOrZero(totalResult.get(platformSum)), valueOrZero(totalResult.get(storeSum))),
                new SalesAmountDetailDTO(valueOrZero(monthlyResult.get(orderAmountSum)), valueOrZero(monthlyResult.get(discountSum)),
                        valueOrZero(monthlyResult.get(platformSum)), valueOrZero(monthlyResult.get(storeSum)))
        );
    }

    private BooleanBuilder salesConditions(final Long storeId, final LocalDateTime calculatedAt) {
        return new BooleanBuilder()
                .and(payment.paymentStatus.eq(PAID))
                .and(order.orderStatus.in(SALES_ORDER_STATUSES))
                .and(payment.paidAt.isNotNull())
                .and(payment.paidAt.loe(calculatedAt))
                .and(JPAExpressions.selectOne()
                        .from(orderGoods)
                        .join(orderGoods.goods, goods)
                        .where(
                                orderGoods.order.eq(order),
                                goods.store.id.eq(storeId)
                        )
                        .exists());
    }

    private StoreSalesSummaryDTO emptySalesSummary() {
        return new StoreSalesSummaryDTO(0L, 0L, 0L, 0L, null,
                SalesAmountDetailDTO.EMPTY, SalesAmountDetailDTO.EMPTY);
    }

    private Long valueOrZero(final Long value) {
        return Objects.requireNonNullElse(value, 0L);
    }
}
