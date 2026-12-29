package com.magambell.server.coupon.domain.repository;

import static com.magambell.server.coupon.domain.entity.QCouponPolicy.couponPolicy;
import static com.magambell.server.coupon.domain.entity.QCouponPolicyVersion.couponPolicyVersion;

import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class CouponPolicyVersionRepositoryImpl implements CouponPolicyVersionRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<CouponPolicyVersion> searchLatestVersions(CouponPolicyListServiceRequest condition, Pageable pageable) {
        BooleanBuilder where = latestVersion();
        if (condition.keyword() != null) {
            where.and(couponPolicyVersion.terms.title.containsIgnoreCase(condition.keyword()));
        }
        if (condition.issuanceEnabled() != null) {
            where.and(couponPolicy.issuanceEnabled.eq(condition.issuanceEnabled()));
        }
        if (condition.issuanceMode() != null) {
            where.and(couponPolicy.issuanceMode.eq(condition.issuanceMode()));
        }
        if (condition.discountType() != null) {
            where.and(couponPolicyVersion.terms.discountType.eq(condition.discountType()));
        }
        if (condition.costBearer() != null) {
            where.and(couponPolicyVersion.terms.costBearer.eq(condition.costBearer()));
        }
        List<CouponPolicyVersion> content = queryFactory.selectFrom(couponPolicyVersion)
                .join(couponPolicyVersion.policy, couponPolicy).fetchJoin()
                .where(where)
                .orderBy(couponPolicy.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(couponPolicyVersion.count()).from(couponPolicyVersion)
                .join(couponPolicyVersion.policy, couponPolicy).where(where).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    @Override
    public List<CouponPolicyVersion> findLatestVersions(List<Long> policyIds) {
        return queryFactory.selectFrom(couponPolicyVersion)
                .join(couponPolicyVersion.policy, couponPolicy).fetchJoin()
                .where(latestVersion().and(couponPolicy.id.in(policyIds)))
                .fetch();
    }

    @Override
    public List<CouponPolicyVersion> findAllVersions(Long policyId) {
        return queryFactory.selectFrom(couponPolicyVersion)
                .join(couponPolicyVersion.policy, couponPolicy).fetchJoin()
                .where(couponPolicy.id.eq(policyId))
                .orderBy(couponPolicyVersion.versionNumber.desc())
                .fetch();
    }

    private BooleanBuilder latestVersion() {
        return new BooleanBuilder(couponPolicyVersion.versionNumber.eq(couponPolicy.latestVersionNumber));
    }
}
