package com.magambell.server.supporters.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import java.util.Collections;
import java.util.Set;

/** name이 null이면 이름을 유지한다. */
public record EditSupportersTeamServiceRequest(String name, Set<Long> addUserIds, Set<Long> removeUserIds) {

    public EditSupportersTeamServiceRequest {
        addUserIds = Set.copyOf(addUserIds);
        removeUserIds = Set.copyOf(removeUserIds);
        if (!Collections.disjoint(addUserIds, removeUserIds)) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
    }
}
