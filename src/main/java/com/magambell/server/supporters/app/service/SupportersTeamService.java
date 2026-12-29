package com.magambell.server.supporters.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.supporters.app.port.in.SupportersTeamUseCase;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamDTO;
import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import com.magambell.server.supporters.app.port.out.SupportersTeamQueryPort;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.user.app.port.out.UserQueryPort;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

/**
 * 개인 추천코드 발급은 회원마다 별도 트랜잭션이 필요하므로 이 서비스에는 트랜잭션을 두지 않는다.
 * 팀과 소속 변경은 SupportersTeamEditor가 한 트랜잭션으로 처리한다.
 */
@Service
@RequiredArgsConstructor
public class SupportersTeamService implements SupportersTeamUseCase {

    private final SupportersTeamEditor teamEditor;
    private final SupportersTeamQueryPort teamQueryPort;
    private final PersonalRewardCodeUseCase personalRewardCodeUseCase;
    private final UserQueryPort userQueryPort;

    @Override
    public SupportersTeamDTO createTeam(String name, Set<Long> userIds) {
        if (userIds.isEmpty()) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
        preparePersonalCodes(userIds);
        return getTeam(teamEditor.create(name, userIds));
    }

    @Override
    public SupportersTeamDTO editTeam(Long teamId, EditSupportersTeamServiceRequest request) {
        preparePersonalCodes(request.addUserIds());
        teamEditor.edit(teamId, request);
        return getTeam(teamId);
    }

    @Override
    public void endTeam(Long teamId) {
        teamEditor.end(teamId);
    }

    @Override
    public SupportersTeamDTO getTeam(Long teamId) {
        SupportersTeam team = teamQueryPort.findActiveTeam(teamId);
        return new SupportersTeamDTO(team.getId(), team.getName(), team.getStartedAt(), teamQueryPort.findMembers(teamId));
    }

    @Override
    public Page<SupportersTeamSummaryDTO> searchTeams(String keyword, int page, int size) {
        return teamQueryPort.searchActiveTeams(keyword, page, size);
    }

    /** 추천코드 도입 전에 가입한 회원도 팀에 연결할 개인 코드를 갖게 한다. */
    private void preparePersonalCodes(Set<Long> userIds) {
        if (!userIds.stream().allMatch(userQueryPort::existsActiveCustomer)) {
            throw new InvalidRequestException(ErrorCode.SUPPORTERS_CUSTOMER_ONLY);
        }
        userIds.forEach(personalRewardCodeUseCase::getMyCode);
    }
}
