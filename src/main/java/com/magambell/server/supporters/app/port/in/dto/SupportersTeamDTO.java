package com.magambell.server.supporters.app.port.in.dto;

import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import java.time.LocalDateTime;
import java.util.List;

/** startedAt은 UTC이다. */
public record SupportersTeamDTO(Long teamId, String name, LocalDateTime startedAt, List<SupportersTeamMemberDTO> members) {
}
