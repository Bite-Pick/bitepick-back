package com.magambell.server.supporters.app.port.in.dto;

import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;

public record SupportersMemberPerformanceDTO(SupportersMemberSummaryDTO member, RewardCountDTO rewardCount) {
}
