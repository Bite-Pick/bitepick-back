package com.magambell.server.supporters.app.port.out.response;

import com.magambell.server.user.domain.enums.UserStatus;

public record SupportersMemberSummaryDTO(Long userId, String name, UserStatus userStatus, String personalCode,
                                         Long teamId, String teamName) {
}
