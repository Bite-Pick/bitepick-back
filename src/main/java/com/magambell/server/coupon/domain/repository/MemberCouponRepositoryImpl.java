package com.magambell.server.coupon.domain.repository;

import static com.magambell.server.coupon.domain.entity.QCouponPolicyVersion.couponPolicyVersion;
import static com.magambell.server.coupon.domain.entity.QMemberCoupon.memberCoupon;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class MemberCouponRepositoryImpl implements MemberCouponRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<MemberCoupon> getMemberCoupons(Long userId, MemberCouponStatus status, LocalDateTime now,
                                               Pageable pageable) {
        BooleanExpression condition = memberCoupon.user.id.eq(userId).and(statusCondition(status, now));
        return findPage(condition, pageable);
    }

    private Page<MemberCoupon> findPage(BooleanExpression condition, Pageable pageable) {
        List<MemberCoupon> content = queryFactory.selectFrom(memberCoupon)
                .join(memberCoupon.policyVersion, couponPolicyVersion).fetchJoin()
                .where(condition)
                .orderBy(memberCoupon.issuedAt.desc(), memberCoupon.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(memberCoupon.count()).from(memberCoupon)
                .join(memberCoupon.policyVersion, couponPolicyVersion).where(condition).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    private BooleanExpression statusCondition(MemberCouponStatus status, LocalDateTime now) {
        if (status == null) {
            // 회수한 쿠폰은 REVOKED로 명시해 조회할 때만 제공한다.
            return memberCoupon.status.ne(MemberCouponStatus.REVOKED);
        }
        return switch (status) {
            case AVAILABLE -> memberCoupon.status.eq(MemberCouponStatus.AVAILABLE).and(memberCoupon.expiresAt.gt(now));
            case EXPIRED -> memberCoupon.status.eq(MemberCouponStatus.EXPIRED)
                    .or(memberCoupon.status.eq(MemberCouponStatus.AVAILABLE).and(memberCoupon.expiresAt.loe(now)));
            case RESERVED, USED, REVOKED -> memberCoupon.status.eq(status);
        };
    }

    @Override
    public List<MemberCoupon> findExpiredAvailableForUpdate(LocalDateTime now, int limit) {
        return queryFactory.selectFrom(memberCoupon)
                .where(memberCoupon.status.eq(MemberCouponStatus.AVAILABLE), memberCoupon.expiresAt.loe(now))
                .orderBy(memberCoupon.id.asc())
                .limit(limit)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .fetch();
    }

    @Override
    public Page<MemberCoupon> getApplicableCoupons(Long userId, int orderAmount, LocalDateTime now, Pageable pageable) {
        if (orderAmount <= 0) {
            return Page.empty(pageable);
        }
        // 반올림 후 할인액이 0원이거나 주문액 이상인 쿠폰은 페이징 전에 제외한다.
        var percentageProduct = couponPolicyVersion.terms.discountValue.castToNum(Long.class).multiply((long) orderAmount);
        BooleanExpression applicableDiscount = couponPolicyVersion.terms.discountType.eq(CouponDiscountType.FIXED_AMOUNT)
                .and(couponPolicyVersion.terms.discountValue.lt(orderAmount))
                .or(couponPolicyVersion.terms.discountType.eq(CouponDiscountType.PERCENTAGE)
                        .and(percentageProduct.goe(50L))
                        .and(percentageProduct.lt((long) orderAmount * 100 - 50)
                                .or(couponPolicyVersion.terms.maximumDiscountAmount.lt(orderAmount))));
        BooleanExpression condition = memberCoupon.user.id.eq(userId)
                .and(statusCondition(MemberCouponStatus.AVAILABLE, now))
                .and(couponPolicyVersion.terms.minimumOrderAmount.loe(orderAmount))
                .and(applicableDiscount);
        return findPage(condition, pageable);
    }

    @Override
    public Optional<MemberCoupon> findOwnedCouponWithPolicy(Long userId, Long memberCouponId) {
        return Optional.ofNullable(queryFactory.selectFrom(memberCoupon)
                .join(memberCoupon.policyVersion, couponPolicyVersion).fetchJoin()
                .where(memberCoupon.id.eq(memberCouponId), memberCoupon.user.id.eq(userId))
                .fetchOne());
    }
}
