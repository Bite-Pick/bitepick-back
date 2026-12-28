package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.app.port.in.ReferralRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.in.SignupRewardUseCase;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.enums.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class SignupRewardService implements SignupRewardUseCase {

    private final UserQueryPort userQueryPort;
    private final PersonalRewardCodeIssuer personalRewardCodeIssuer;
    private final ReferralRegistrationUseCase referralRegistrationUseCase;

    @Override
    public void completeSignup(Long userId, String referralCode) {
        boolean hasReferralCode = referralCode != null && !referralCode.isBlank();
        if (userQueryPort.findById(userId).getUserRole() != UserRole.CUSTOMER) {
            if (hasReferralCode) {
                throw new InvalidRequestException(ErrorCode.REFERRAL_CUSTOMER_ONLY);
            }
            return;
        }
        personalRewardCodeIssuer.issueForNewMember(userId);
        if (hasReferralCode) {
            referralRegistrationUseCase.registerAtSignup(userId, referralCode);
        }
    }
}
