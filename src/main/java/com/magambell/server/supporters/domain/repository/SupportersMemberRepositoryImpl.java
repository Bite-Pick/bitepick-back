package com.magambell.server.supporters.domain.repository;

import static com.magambell.server.rewardcode.domain.entity.QCodeRegistration.codeRegistration;
import static com.magambell.server.rewardcode.domain.entity.QRewardCode.rewardCode;
import static com.magambell.server.rewardcode.domain.entity.QRewardGrant.rewardGrant;
import static com.magambell.server.supporters.domain.entity.QSupportersMember.supportersMember;
import static com.magambell.server.supporters.domain.entity.QSupportersTeam.supportersTeam;
import static com.magambell.server.user.domain.entity.QUser.user;

import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@RequiredArgsConstructor
public class SupportersMemberRepositoryImpl implements SupportersMemberRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<SupportersCandidateDTO> searchCandidates(String keyword, Pageable pageable) {
        BooleanBuilder where = new BooleanBuilder(user.userRole.eq(UserRole.CUSTOMER))
                .and(user.userStatus.eq(UserStatus.ACTIVE))
                .and(JPAExpressions.selectOne().from(supportersMember)
                        .where(supportersMember.userId.eq(user.id)).notExists());
        if (keyword != null) {
            where.and(user.name.containsIgnoreCase(keyword)
                    .or(user.nickName.containsIgnoreCase(keyword))
                    .or(user.email.containsIgnoreCase(keyword))
                    .or(rewardCode.code.containsIgnoreCase(keyword)));
        }
        List<SupportersCandidateDTO> content = queryFactory
                .select(Projections.constructor(SupportersCandidateDTO.class,
                        user.id, user.name, user.nickName, user.email, rewardCode.code))
                .from(user)
                .leftJoin(rewardCode).on(rewardCode.ownerId.eq(user.id))
                .where(where)
                .orderBy(user.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(user.count()).from(user)
                .leftJoin(rewardCode).on(rewardCode.ownerId.eq(user.id))
                .where(where).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    @Override
    public List<SupportersTeamMemberDTO> findTeamMembers(Long teamId) {
        return queryFactory
                .select(Projections.constructor(SupportersTeamMemberDTO.class,
                        user.id, user.name, user.nickName, user.email, rewardCode.code, user.userStatus))
                .from(supportersMember)
                .join(user).on(user.id.eq(supportersMember.userId))
                .leftJoin(rewardCode).on(rewardCode.ownerId.eq(user.id))
                .where(supportersMember.team.id.eq(teamId))
                .orderBy(supportersMember.id.asc())
                .fetch();
    }

    @Override
    public Page<SupportersMemberSummaryDTO> findMemberSummaries(Long teamId, Pageable pageable) {
        BooleanExpression inTeam = teamId == null ? null : supportersMember.team.id.eq(teamId);
        List<SupportersMemberSummaryDTO> content = queryFactory
                .select(Projections.constructor(SupportersMemberSummaryDTO.class,
                        user.id, user.name, user.userStatus, rewardCode.code, supportersTeam.id, supportersTeam.name))
                .from(supportersMember)
                .join(supportersMember.team, supportersTeam)
                .join(user).on(user.id.eq(supportersMember.userId))
                .leftJoin(rewardCode).on(rewardCode.ownerId.eq(user.id))
                .where(inTeam)
                .orderBy(supportersTeam.id.desc(), supportersMember.id.asc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(supportersMember.count()).from(supportersMember).where(inTeam).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }

    @Override
    public Map<Long, RewardCountDTO> countRewardsByMember(List<Long> userIds) {
        return countRewards(supportersMember.userId, supportersMember.userId.in(userIds));
    }

    @Override
    public Map<Long, RewardCountDTO> countRewardsByTeam(List<Long> teamIds) {
        return countRewards(supportersMember.team.id, supportersMember.team.id.in(teamIds));
    }

    /**
     * 바이트픽 코드는 소유자가 없으므로 개인 추천코드의 등록 건만 집계된다.
     * 지급 이력은 대상별로 나뉘어 있어 등록 건을 중복 없이 세야 양쪽 지급이 한 번으로 계산된다.
     */
    private Map<Long, RewardCountDTO> countRewards(NumberPath<Long> groupId, BooleanExpression target) {
        NumberExpression<Long> first = countRegistrations(RewardStage.REGISTRATION);
        NumberExpression<Long> second = countRegistrations(RewardStage.FIRST_ORDER);
        return queryFactory.select(groupId, first, second)
                .from(supportersMember)
                .join(rewardCode).on(rewardCode.ownerId.eq(supportersMember.userId))
                .join(codeRegistration).on(codeRegistration.rewardCode.id.eq(rewardCode.id))
                .join(rewardGrant).on(rewardGrant.registration.id.eq(codeRegistration.id))
                .where(target, rewardGrant.status.in(RewardGrantStatus.ISSUED, RewardGrantStatus.REVOKED))
                .groupBy(groupId)
                .fetch().stream()
                .collect(Collectors.toMap(row -> row.get(groupId),
                        row -> new RewardCountDTO(row.get(first), row.get(second))));
    }

    private NumberExpression<Long> countRegistrations(RewardStage stage) {
        return new CaseBuilder().when(rewardGrant.stage.eq(stage)).then(codeRegistration.id)
                .otherwise((Long) null).countDistinct();
    }
}
