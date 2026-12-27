package com.magambell.server.rewardcode.app.port.in.dto;

import com.magambell.server.rewardcode.domain.entity.RewardCode;

public record PersonalRewardCodeDTO(String code) {

    public static PersonalRewardCodeDTO from(RewardCode rewardCode) {
        return new PersonalRewardCodeDTO(rewardCode.getCode());
    }
}
