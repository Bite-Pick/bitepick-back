package com.magambell.server.supporters.app.service;

import com.magambell.server.supporters.app.port.in.SupportersPerformanceUseCase;
import com.magambell.server.supporters.app.port.in.dto.SupportersMemberPerformanceDTO;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamPerformanceDTO;
import com.magambell.server.supporters.app.port.out.SupportersPerformanceQueryPort;
import com.magambell.server.supporters.app.port.out.SupportersTeamQueryPort;
import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SupportersPerformanceService implements SupportersPerformanceUseCase {

    private final SupportersPerformanceQueryPort performanceQueryPort;
    private final SupportersTeamQueryPort teamQueryPort;

    @Override
    public Page<SupportersMemberPerformanceDTO> getMemberPerformances(Long teamId, int page, int size) {
        if (teamId != null) {
            teamQueryPort.findActiveTeam(teamId);
        }
        Page<SupportersMemberSummaryDTO> members = performanceQueryPort.findMembers(teamId, page, size);
        Map<Long, RewardCountDTO> counts = performanceQueryPort.countByMember(
                members.stream().map(SupportersMemberSummaryDTO::userId).toList());
        return members.map(member -> new SupportersMemberPerformanceDTO(member,
                counts.getOrDefault(member.userId(), RewardCountDTO.NONE)));
    }

    @Override
    public Page<SupportersTeamPerformanceDTO> getTeamPerformances(int page, int size) {
        Page<SupportersTeamSummaryDTO> teams = teamQueryPort.searchActiveTeams(null, page, size);
        Map<Long, RewardCountDTO> counts = performanceQueryPort.countByTeam(
                teams.stream().map(SupportersTeamSummaryDTO::teamId).toList());
        return teams.map(team -> new SupportersTeamPerformanceDTO(team,
                counts.getOrDefault(team.teamId(), RewardCountDTO.NONE)));
    }
}
