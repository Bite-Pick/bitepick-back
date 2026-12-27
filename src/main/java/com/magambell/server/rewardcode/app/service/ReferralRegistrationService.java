package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.app.port.in.ReferralRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationCommandPort;
import com.magambell.server.rewardcode.app.port.out.ReferralQueryPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ReferralRegistrationService implements ReferralRegistrationUseCase {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final ReferralQueryPort referralQueryPort;
    private final CodeRegistrationCommandPort registrationCommandPort;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public ReferralRegistrationService(RewardCodeQueryPort rewardCodeQueryPort, ReferralQueryPort referralQueryPort,
                                       CodeRegistrationCommandPort registrationCommandPort, UserQueryPort userQueryPort,
                                       @Qualifier("couponClock") Clock clock) {
        this.rewardCodeQueryPort = rewardCodeQueryPort;
        this.referralQueryPort = referralQueryPort;
        this.registrationCommandPort = registrationCommandPort;
        this.userQueryPort = userQueryPort;
        this.clock = clock;
    }

    @Override
    public void registerAtSignup(Long registrantId, String code) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        User registrant = userQueryPort.findById(registrantId);
        validateRegistrant(registrant);
        RewardCode rewardCode = rewardCodeQueryPort.findByCode(new RewardCodeText(code));
        validateCode(rewardCode, registrantId, now);
        ReferralRewardSetting setting = referralQueryPort.findLatestSetting()
                .filter(ReferralRewardSetting::isEnabled)
                .orElseThrow(() -> new InvalidRequestException(ErrorCode.REFERRAL_NOT_AVAILABLE));

        CodeRegistration registration = CodeRegistration.referral(rewardCode, registrantId, setting, now);
        registrationCommandPort.saveReferral(registration, Referral.of(registration));
    }

    private void validateRegistrant(User registrant) {
        if (registrant.getUserRole() != UserRole.CUSTOMER) {
            throw new InvalidRequestException(ErrorCode.REFERRAL_CUSTOMER_ONLY);
        }
        // 탈퇴 후 재가입하거나 다른 소셜 계정으로 가입해 친구 추천 혜택을 반복해서 받는 것을 막는다.
        if (userQueryPort.existsOtherCustomerByEmail(registrant.getEmail(), registrant.getId())) {
            throw new InvalidRequestException(ErrorCode.REFERRAL_EXISTING_CUSTOMER);
        }
        if (referralQueryPort.existsByInvitee(registrant.getId())) {
            throw new DuplicateException(ErrorCode.REFERRAL_ALREADY_EXISTS);
        }
    }

    private void validateCode(RewardCode rewardCode, Long registrantId, LocalDateTime now) {
        if (rewardCode.getCodeType() != RewardCodeType.PERSONAL) {
            throw new InvalidRequestException(ErrorCode.REFERRAL_CODE_REQUIRED);
        }
        rewardCode.validateRegistrable(now);
        Long inviterId = rewardCode.getOwnerId();
        if (Objects.equals(inviterId, registrantId)) {
            throw new InvalidRequestException(ErrorCode.SELF_REFERRAL_NOT_ALLOWED);
        }
        if (!userQueryPort.existsActiveCustomer(inviterId)) {
            throw new InvalidRequestException(ErrorCode.REFERRAL_INVITER_UNAVAILABLE);
        }
        if (referralQueryPort.existsBetween(inviterId, registrantId)) {
            throw new DuplicateException(ErrorCode.MUTUAL_REFERRAL_NOT_ALLOWED);
        }
    }
}
