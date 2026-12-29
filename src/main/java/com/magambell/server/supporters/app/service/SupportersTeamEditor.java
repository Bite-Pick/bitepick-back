package com.magambell.server.supporters.app.service;

import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import com.magambell.server.supporters.app.port.out.SupportersTeamCommandPort;
import com.magambell.server.supporters.app.port.out.SupportersTeamQueryPort;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 팀과 소속 회원을 한 트랜잭션에서 변경한다. 팀을 먼저 잠가 같은 팀의 수정과 종료가 섞이지 않게 한다. */
@Component
@Transactional
public class SupportersTeamEditor {

    private final SupportersTeamQueryPort teamQueryPort;
    private final SupportersTeamCommandPort teamCommandPort;
    private final Clock clock;

    public SupportersTeamEditor(SupportersTeamQueryPort teamQueryPort, SupportersTeamCommandPort teamCommandPort,
                                @Qualifier("couponClock") Clock clock) {
        this.teamQueryPort = teamQueryPort;
        this.teamCommandPort = teamCommandPort;
        this.clock = clock;
    }

    public Long create(String name, Set<Long> userIds) {
        SupportersTeam team = teamCommandPort.saveTeam(SupportersTeam.start(name, now()));
        teamCommandPort.addMembers(team, userIds);
        return team.getId();
    }

    public void edit(Long teamId, EditSupportersTeamServiceRequest request) {
        SupportersTeam team = teamQueryPort.findActiveTeamForUpdate(teamId);
        if (request.name() != null) {
            team.rename(request.name());
            teamCommandPort.saveTeam(team);
        }
        teamCommandPort.removeMembers(team, request.removeUserIds());
        // 이미 이 팀에 있는 회원을 다시 추가하는 요청은 그대로 성공시킨다.
        Set<Long> newUserIds = new HashSet<>(request.addUserIds());
        teamQueryPort.findMemberUserIds(teamId).forEach(newUserIds::remove);
        teamCommandPort.addMembers(team, newUserIds);
    }

    public void end(Long teamId) {
        SupportersTeam team = teamQueryPort.findActiveTeamForUpdate(teamId);
        team.end(now());
        teamCommandPort.saveTeam(team);
        teamCommandPort.removeAllMembers(team);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
}
