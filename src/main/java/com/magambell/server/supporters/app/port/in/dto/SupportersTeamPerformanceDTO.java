package com.magambell.server.supporters.app.port.in.dto;

import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;

public record SupportersTeamPerformanceDTO(SupportersTeamSummaryDTO team, RewardCountDTO rewardCount) {
}
