package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.magambell.server.rewardcode.domain.repository.RewardCodeRepository;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class RewardCodeQueryAdapter implements RewardCodeQueryPort {

    private final RewardCodeRepository rewardCodeRepository;
    private final EntityManager entityManager;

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
    public RewardCode findPromotion(Long rewardCodeId) {
        return rewardCodeRepository.findByIdAndCodeType(rewardCodeId, RewardCodeType.PROMOTION)
                .orElseThrow(() -> new NotFoundException(ErrorCode.REWARD_CODE_NOT_FOUND));
    }

    @Override
    public Page<RewardCode> searchPromotions(PromotionCodeListServiceRequest request) {
        return rewardCodeRepository.searchPromotions(request, PageRequest.of(request.page() - 1, request.size()));
    }

    @Override
    public RewardCode findPromotionForUpdate(Long rewardCodeId) {
        RewardCode rewardCode = findPromotion(rewardCodeId);
        lockAndRefresh(rewardCode);
        return rewardCode;
    }

    @Override
    public void lockAndRefresh(RewardCode rewardCode) {
        entityManager.refresh(rewardCode, LockModeType.PESSIMISTIC_WRITE);
    }

    @Override
    public boolean exists(RewardCodeText code) {
        return rewardCodeRepository.existsByCode(code.value());
    }
}
