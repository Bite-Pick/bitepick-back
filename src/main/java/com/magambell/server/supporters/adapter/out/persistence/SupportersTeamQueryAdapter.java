package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.supporters.app.port.out.SupportersTeamQueryPort;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.supporters.domain.repository.SupportersMemberRepository;
import com.magambell.server.supporters.domain.repository.SupportersTeamRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class SupportersTeamQueryAdapter implements SupportersTeamQueryPort {

    private final SupportersTeamRepository teamRepository;
    private final SupportersMemberRepository memberRepository;

    @Override
    public SupportersTeam findActiveTeam(Long teamId) {
        return teamRepository.findByIdAndEndedAtIsNull(teamId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.SUPPORTERS_TEAM_NOT_FOUND));
    }

    @Override
    public SupportersTeam findActiveTeamForUpdate(Long teamId) {
        return teamRepository.findWithLockByIdAndEndedAtIsNull(teamId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.SUPPORTERS_TEAM_NOT_FOUND));
    }

    @Override
    public List<Long> findMemberUserIds(Long teamId) {
        return memberRepository.findUserIdsByTeamId(teamId);
    }

    @Override
    public List<SupportersTeamMemberDTO> findMembers(Long teamId) {
        return memberRepository.findTeamMembers(teamId);
    }

    @Override
    public Page<SupportersTeamSummaryDTO> searchActiveTeams(String keyword, int page, int size) {
        return teamRepository.searchActiveTeams(keyword, PageRequest.of(page - 1, size));
    }
}
