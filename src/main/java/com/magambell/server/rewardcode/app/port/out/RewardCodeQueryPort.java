package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.util.Optional;

public interface RewardCodeQueryPort {

    Optional<RewardCode> findPersonalCode(Long ownerId);

    boolean exists(RewardCodeText code);
}
