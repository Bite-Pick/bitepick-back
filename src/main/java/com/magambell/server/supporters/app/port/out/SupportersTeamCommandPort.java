package com.magambell.server.supporters.app.port.out;

import com.magambell.server.supporters.domain.entity.SupportersTeam;
import java.util.Collection;

public interface SupportersTeamCommandPort {

    SupportersTeam saveTeam(SupportersTeam team);

    /** 이미 다른 팀에 소속된 회원이 있으면 DuplicateException이 발생한다. */
    void addMembers(SupportersTeam team, Collection<Long> userIds);

    /** 이 팀에 소속되지 않은 회원은 무시한다. */
    void removeMembers(SupportersTeam team, Collection<Long> userIds);

    void removeAllMembers(SupportersTeam team);
}
