package com.magambell.server.supporters.app.port.out;

import com.magambell.server.supporters.domain.entity.SupportersTeam;
import java.util.List;

/** 활동이 종료된 팀은 찾을 수 없는 것으로 처리한다. */
public interface SupportersTeamQueryPort {

    SupportersTeam findActiveTeam(Long teamId);

    /** 팀을 잠근다. 트랜잭션의 첫 조회로 호출하면 이후 조회가 잠금 이후의 데이터를 읽는다. */
    SupportersTeam findActiveTeamForUpdate(Long teamId);

    List<Long> findMemberUserIds(Long teamId);
}
