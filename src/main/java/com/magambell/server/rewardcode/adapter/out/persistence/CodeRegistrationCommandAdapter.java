package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationCommandPort;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.repository.CodeRegistrationRepository;
import com.magambell.server.rewardcode.domain.repository.ReferralRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

@Adapter
@RequiredArgsConstructor
public class CodeRegistrationCommandAdapter implements CodeRegistrationCommandPort {

    private final CodeRegistrationRepository registrationRepository;
    private final ReferralRepository referralRepository;

    @Override
    public void saveReferral(CodeRegistration registration, Referral referral) {
        try {
            registrationRepository.save(registration);
            referralRepository.saveAndFlush(referral);
        } catch (DataIntegrityViolationException e) {
            // 사전 검증 이후 동시에 저장된 관계는 UNIQUE 제약으로 막는다.
            throw new DuplicateException(ErrorCode.REFERRAL_ALREADY_EXISTS);
        }
    }
}
