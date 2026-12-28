package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.repository.RewardCodeRepository;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class RewardCodeQueryAdapter implements RewardCodeQueryPort {

    private final RewardCodeRepository rewardCodeRepository;

    @Override
    public Optional<RewardCode> findPersonalCode(Long ownerId) {
        return rewardCodeRepository.findByOwnerId(ownerId);
    }

    @Override
    public RewardCode findByCode(RewardCodeText code) {
        return rewardCodeRepository.findByCode(code.value())
                .orElseThrow(() -> new NotFoundException(ErrorCode.REWARD_CODE_NOT_FOUND));
    }

    @Override
    public boolean exists(RewardCodeText code) {
        return rewardCodeRepository.existsByCode(code.value());
    }
}
