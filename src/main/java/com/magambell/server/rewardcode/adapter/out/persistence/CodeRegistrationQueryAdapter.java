package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationQueryPort;
import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.repository.CodeRegistrationRepository;
import com.magambell.server.rewardcode.domain.repository.RewardGrantRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class CodeRegistrationQueryAdapter implements CodeRegistrationQueryPort {

    private final CodeRegistrationRepository registrationRepository;
    private final RewardGrantRepository grantRepository;

    @Override
    public Optional<CodeRegistration> find(Long registrantId, Long rewardCodeId) {
        return registrationRepository.findByRegistrantIdAndRewardCodeId(registrantId, rewardCodeId);
    }

    @Override
    public CodeRegistration getCommitted(Long registrantId, Long rewardCodeId) {
        return registrationRepository.findCommitted(registrantId, rewardCodeId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CODE_REGISTRATION_NOT_FOUND));
    }

    @Override
    public Long getIssuedCouponId(CodeRegistration promotionRegistration) {
        return grantRepository.findByRegistrationIdAndStageAndRecipientRole(promotionRegistration.getId(),
                        RewardStage.REGISTRATION, RewardRecipientRole.REGISTRANT)
                .map(RewardGrant::getMemberCouponId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CODE_REGISTRATION_NOT_FOUND));
    }

    @Override
    public Map<Long, Long> countRegistrants(List<Long> rewardCodeIds) {
        return rewardCodeIds.isEmpty() ? Map.of() : registrationRepository.countRegistrants(rewardCodeIds);
    }

    @Override
    public Page<PromotionCodeRegistrationDTO> findPromotionRegistrations(Long rewardCodeId, int page, int size) {
        return registrationRepository.findPromotionRegistrations(rewardCodeId, PageRequest.of(page - 1, size));
    }
}
