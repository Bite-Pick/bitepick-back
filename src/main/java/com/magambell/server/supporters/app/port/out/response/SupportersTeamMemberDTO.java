package com.magambell.server.supporters.app.port.out.response;

import com.magambell.server.user.domain.enums.UserStatus;

public record SupportersTeamMemberDTO(Long userId, String name, String nickName, String email, String personalCode,
                                      UserStatus userStatus) {
}
