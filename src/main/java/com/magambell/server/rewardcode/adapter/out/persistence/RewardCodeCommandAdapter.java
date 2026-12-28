package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.rewardcode.app.port.out.RewardCodeCommandPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.repository.RewardCodeRepository;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class RewardCodeCommandAdapter implements RewardCodeCommandPort {

    private final RewardCodeRepository rewardCodeRepository;

    @Override
    public RewardCode save(RewardCode rewardCode) {
        return rewardCodeRepository.saveAndFlush(rewardCode);
    }

    @Override
    public boolean tryIncreaseIssuedCount(Long rewardCodeId) {
        return rewardCodeRepository.increaseIssuedCountWithinLimit(rewardCodeId) == 1;
    }
}
