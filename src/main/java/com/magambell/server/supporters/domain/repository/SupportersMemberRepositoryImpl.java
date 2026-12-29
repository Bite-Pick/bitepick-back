package com.magambell.server.supporters.domain.repository;

import static com.magambell.server.rewardcode.domain.entity.QRewardCode.rewardCode;
import static com.magambell.server.supporters.domain.entity.QSupportersMember.supportersMember;
import static com.magambell.server.user.domain.entity.QUser.user;

import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Projections;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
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
}
