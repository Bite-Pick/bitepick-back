package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.rewardcode.app.port.in.ReferralRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationCommandPort;
import com.magambell.server.rewardcode.app.port.out.ReferralQueryPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.rewardcode.domain.value.RewardIssueKey;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
    private final CouponRewardUseCase couponRewardUseCase;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public ReferralRegistrationService(RewardCodeQueryPort rewardCodeQueryPort, ReferralQueryPort referralQueryPort,
                                       CodeRegistrationCommandPort registrationCommandPort,
                                       CouponRewardUseCase couponRewardUseCase, UserQueryPort userQueryPort,
                                       @Qualifier("couponClock") Clock clock) {
        this.rewardCodeQueryPort = rewardCodeQueryPort;
        this.referralQueryPort = referralQueryPort;
        this.registrationCommandPort = registrationCommandPort;
        this.couponRewardUseCase = couponRewardUseCase;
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
        List<RoleReward> immediateRewards = findRewards(setting, RewardStage.REGISTRATION);
        // 지금 지급할 수 없는 정책은 약속하지 않는다. 이후의 정책 변경·중단은 이 등록 건의 2차 지급에 영향을 주지 않는다.
        List<RoleReward> firstOrderRewards = findRewards(setting, RewardStage.FIRST_ORDER);

        List<RewardGrant> grants = new ArrayList<>(issueNow(registration, immediateRewards, now));
        firstOrderRewards.forEach(reward -> grants.add(RewardGrant.awaitingFirstOrder(registration, reward.role(),
                reward.policy().policyId(), reward.policy().versionNumber())));
        registrationCommandPort.saveReferral(registration, Referral.of(registration), grants);
    }

    private List<RoleReward> findRewards(ReferralRewardSetting setting, RewardStage stage) {
        return Arrays.stream(RewardRecipientRole.values())
                .filter(role -> setting.policyIdFor(stage, role) != null)
                .map(role -> new RoleReward(role, couponRewardUseCase.getIssuablePolicy(setting.policyIdFor(stage, role))))
                .toList();
    }

    private List<RewardGrant> issueNow(CodeRegistration registration, List<RoleReward> rewards, LocalDateTime now) {
        Long registrantId = registration.getRegistrantId();
        var coupons = couponRewardUseCase.issueRewards(rewards.stream()
                .map(reward -> new IssueRewardCouponServiceRequest(
                        reward.role() == RewardRecipientRole.INVITER ? registration.getInviterId() : registrantId,
                        reward.policy().policyId(), reward.policy().versionNumber(), CouponIssueSource.REFERRAL,
                        RewardIssueKey.referral(RewardStage.REGISTRATION, reward.role(), registrantId)))
                .toList());
        List<RewardGrant> grants = new ArrayList<>();
        for (int i = 0; i < rewards.size(); i++) {
            RoleReward reward = rewards.get(i);
            grants.add(RewardGrant.issuedAtRegistration(registration, reward.role(), reward.policy().policyId(),
                    reward.policy().versionNumber(), coupons.get(i).coupon().memberCouponId(), now));
        }
        return grants;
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

    private record RoleReward(RewardRecipientRole role, CouponPolicyDTO policy) {
    }
}
