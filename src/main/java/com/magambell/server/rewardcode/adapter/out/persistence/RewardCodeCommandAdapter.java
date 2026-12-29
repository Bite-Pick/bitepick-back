package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.rewardcode.app.port.out.RewardCodeCommandPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.repository.RewardCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

@Adapter
@RequiredArgsConstructor
public class RewardCodeCommandAdapter implements RewardCodeCommandPort {

    private final RewardCodeRepository rewardCodeRepository;

    @Override
    public RewardCode save(RewardCode rewardCode) {
        return rewardCodeRepository.saveAndFlush(rewardCode);
    }

    @Override
    public RewardCode savePromotion(RewardCode rewardCode) {
        try {
            return rewardCodeRepository.saveAndFlush(rewardCode);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateException(ErrorCode.REWARD_CODE_DUPLICATED);
        }
    }

    @Override
    public boolean tryIncreaseIssuedCount(Long rewardCodeId) {
        return rewardCodeRepository.increaseIssuedCountWithinLimit(rewardCodeId) == 1;
    }
}
