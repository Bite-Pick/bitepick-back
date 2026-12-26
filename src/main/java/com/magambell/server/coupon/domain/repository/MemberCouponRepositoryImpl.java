package com.magambell.server.coupon.domain.repository;

import static com.magambell.server.coupon.domain.entity.QCouponPolicyVersion.couponPolicyVersion;
import static com.magambell.server.coupon.domain.entity.QMemberCoupon.memberCoupon;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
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
        List<MemberCoupon> content = queryFactory.selectFrom(memberCoupon)
                .join(memberCoupon.policyVersion, couponPolicyVersion).fetchJoin()
                .where(condition)
                .orderBy(memberCoupon.issuedAt.desc(), memberCoupon.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(memberCoupon.count()).from(memberCoupon).where(condition).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    private BooleanExpression statusCondition(MemberCouponStatus status, LocalDateTime now) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case AVAILABLE -> memberCoupon.status.eq(MemberCouponStatus.AVAILABLE).and(memberCoupon.expiresAt.gt(now));
            case EXPIRED -> memberCoupon.status.eq(MemberCouponStatus.EXPIRED)
                    .or(memberCoupon.status.eq(MemberCouponStatus.AVAILABLE).and(memberCoupon.expiresAt.loe(now)));
            case RESERVED, USED -> memberCoupon.status.eq(status);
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
}
