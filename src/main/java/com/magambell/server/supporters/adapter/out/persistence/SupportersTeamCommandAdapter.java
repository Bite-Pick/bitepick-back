package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.supporters.app.port.out.SupportersTeamCommandPort;
import com.magambell.server.supporters.domain.entity.SupportersMember;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.supporters.domain.repository.SupportersMemberRepository;
import com.magambell.server.supporters.domain.repository.SupportersTeamRepository;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

@Adapter
@RequiredArgsConstructor
public class SupportersTeamCommandAdapter implements SupportersTeamCommandPort {

    private final SupportersTeamRepository teamRepository;
    private final SupportersMemberRepository memberRepository;

    @Override
    public SupportersTeam saveTeam(SupportersTeam team) {
        return teamRepository.saveAndFlush(team);
    }

    @Override
    public void addMembers(SupportersTeam team, Collection<Long> userIds) {
        try {
            // 두 관리자가 겹치는 회원을 동시에 선택해도 교착 상태가 되지 않도록 회원 ID순으로 저장한다.
            memberRepository.saveAllAndFlush(userIds.stream().sorted()
                    .map(userId -> SupportersMember.join(team, userId)).toList());
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateException(ErrorCode.SUPPORTERS_MEMBER_ALREADY_ASSIGNED);
        }
    }

    @Override
    public void removeMembers(SupportersTeam team, Collection<Long> userIds) {
        if (!userIds.isEmpty()) {
            memberRepository.deleteByTeamIdAndUserIds(team.getId(), userIds);
        }
    }

    @Override
    public void removeAllMembers(SupportersTeam team) {
        memberRepository.deleteByTeamId(team.getId());
    }
}
