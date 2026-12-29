package com.magambell.server.supporters.domain.repository;

import static com.magambell.server.supporters.domain.entity.QSupportersMember.supportersMember;
import static com.magambell.server.supporters.domain.entity.QSupportersTeam.supportersTeam;

import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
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
public class SupportersTeamRepositoryImpl implements SupportersTeamRepositoryCustom {

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<SupportersTeamSummaryDTO> searchActiveTeams(String keyword, Pageable pageable) {
        BooleanBuilder where = new BooleanBuilder(supportersTeam.endedAt.isNull());
        if (keyword != null) {
            where.and(supportersTeam.name.containsIgnoreCase(keyword));
        }
        List<SupportersTeamSummaryDTO> content = queryFactory
                .select(Projections.constructor(SupportersTeamSummaryDTO.class,
                        supportersTeam.id, supportersTeam.name, supportersTeam.startedAt,
                        JPAExpressions.select(supportersMember.count()).from(supportersMember)
                                .where(supportersMember.team.id.eq(supportersTeam.id))))
                .from(supportersTeam)
                .where(where)
                .orderBy(supportersTeam.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory.select(supportersTeam.count()).from(supportersTeam).where(where).fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0L : total);
    }
}
