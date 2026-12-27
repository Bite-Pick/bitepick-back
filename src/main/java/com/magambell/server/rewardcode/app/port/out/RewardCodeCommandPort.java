package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardCode;

public interface RewardCodeCommandPort {

    RewardCode save(RewardCode rewardCode);
}
