package com.magambell.server.rewardcode.domain.repository;

import static com.magambell.server.rewardcode.domain.entity.QRewardCode.rewardCode;

import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class RewardCodeRepositoryImpl implements RewardCodeRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<RewardCode> searchPromotions(PromotionCodeListServiceRequest condition, Pageable pageable) {
        BooleanBuilder where = new BooleanBuilder(rewardCode.codeType.eq(RewardCodeType.PROMOTION));
        if (condition.keyword() != null) {
            where.and(rewardCode.code.containsIgnoreCase(condition.keyword()));
        }
        if (condition.active() != null) {
            where.and(rewardCode.active.eq(condition.active()));
        }
        if (condition.couponPolicyId() != null) {
            where.and(rewardCode.couponPolicyId.eq(condition.couponPolicyId()));
        }
        if (condition.periodFrom() != null) {
            where.and(rewardCode.registrationEndsAt.isNull().or(rewardCode.registrationEndsAt.gt(condition.periodFrom())));
        }
        if (condition.periodTo() != null) {
            where.and(rewardCode.registrationStartsAt.isNull().or(rewardCode.registrationStartsAt.lt(condition.periodTo())));
        }
        List<RewardCode> content = queryFactory.selectFrom(rewardCode)
                .where(where)
                .orderBy(rewardCode.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(rewardCode.count()).from(rewardCode).where(where).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }
}
