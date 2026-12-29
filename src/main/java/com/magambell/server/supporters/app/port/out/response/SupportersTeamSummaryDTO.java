package com.magambell.server.supporters.app.port.out.response;

import java.time.LocalDateTime;

public record SupportersTeamSummaryDTO(Long teamId, String name, LocalDateTime startedAt, long memberCount) {
}
