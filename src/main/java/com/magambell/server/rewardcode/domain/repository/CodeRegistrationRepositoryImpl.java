package com.magambell.server.rewardcode.domain.repository;

import static com.magambell.server.coupon.domain.entity.QCouponPolicyVersion.couponPolicyVersion;
import static com.magambell.server.coupon.domain.entity.QMemberCoupon.memberCoupon;
import static com.magambell.server.rewardcode.domain.entity.QCodeRegistration.codeRegistration;
import static com.magambell.server.rewardcode.domain.entity.QRewardGrant.rewardGrant;
import static com.magambell.server.user.domain.entity.QUser.user;

import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import com.querydsl.core.types.Projections;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class CodeRegistrationRepositoryImpl implements CodeRegistrationRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Map<Long, Long> countRegistrants(List<Long> rewardCodeIds) {
        return queryFactory.select(codeRegistration.rewardCode.id, codeRegistration.count())
                .from(codeRegistration)
                .where(codeRegistration.rewardCode.id.in(rewardCodeIds))
                .groupBy(codeRegistration.rewardCode.id)
                .fetch().stream()
                .collect(Collectors.toMap(row -> row.get(codeRegistration.rewardCode.id),
                        row -> row.get(codeRegistration.count())));
    }

    @Override
    public Page<PromotionCodeRegistrationDTO> findPromotionRegistrations(Long rewardCodeId, Pageable pageable) {
        // 바이트픽 코드의 등록 건에는 지급 이력이 정확히 하나씩 있으므로 조인해도 행이 늘어나지 않는다.
        List<PromotionCodeRegistrationDTO> content = queryFactory
                .select(Projections.constructor(PromotionCodeRegistrationDTO.class,
                        codeRegistration.id, user.id, user.name, user.nickName, user.email,
                        codeRegistration.registeredAt, rewardGrant.status, memberCoupon.id,
                        couponPolicyVersion.terms.title, memberCoupon.status, memberCoupon.expiresAt))
                .from(codeRegistration)
                .join(user).on(user.id.eq(codeRegistration.registrantId))
                .join(rewardGrant).on(rewardGrant.registration.id.eq(codeRegistration.id))
                .join(memberCoupon).on(memberCoupon.id.eq(rewardGrant.memberCouponId))
                .join(memberCoupon.policyVersion, couponPolicyVersion)
                .where(codeRegistration.rewardCode.id.eq(rewardCodeId))
                .orderBy(codeRegistration.registeredAt.desc(), codeRegistration.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(codeRegistration.count()).from(codeRegistration)
                .where(codeRegistration.rewardCode.id.eq(rewardCodeId)).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }
}
