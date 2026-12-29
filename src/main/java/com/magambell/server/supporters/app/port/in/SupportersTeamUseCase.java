package com.magambell.server.supporters.app.port.in;

import com.magambell.server.supporters.app.port.in.dto.SupportersTeamDTO;
import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import java.util.Set;
import org.springframework.data.domain.Page;

public interface SupportersTeamUseCase {

    /** 활동을 시작한다. 개인 추천코드가 없는 회원에게는 코드를 발급한다. */
    SupportersTeamDTO createTeam(String name, Set<Long> userIds);

    SupportersTeamDTO editTeam(Long teamId, EditSupportersTeamServiceRequest request);

    /** 활동을 종료하고 모든 회원의 소속을 해제한다. */
    void endTeam(Long teamId);

    SupportersTeamDTO getTeam(Long teamId);

    /** 활동 중인 팀을 최근 등록한 순서로 반환한다. keyword가 null이면 전체이며, page는 1부터 시작한다. */
    Page<SupportersTeamSummaryDTO> searchTeams(String keyword, int page, int size);
}
