package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.RewardCouponOutcome;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.CodeRegistrationDTO;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationCommandPort;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationQueryPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeCommandPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.rewardcode.domain.value.RewardIssueKey;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PromotionCodeRegistrationService implements PromotionCodeRegistrationUseCase {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final RewardCodeCommandPort rewardCodeCommandPort;
    private final CodeRegistrationQueryPort registrationQueryPort;
    private final CodeRegistrationCommandPort registrationCommandPort;
    private final CouponRewardUseCase couponRewardUseCase;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public PromotionCodeRegistrationService(RewardCodeQueryPort rewardCodeQueryPort,
                                            RewardCodeCommandPort rewardCodeCommandPort,
                                            CodeRegistrationQueryPort registrationQueryPort,
                                            CodeRegistrationCommandPort registrationCommandPort,
                                            CouponRewardUseCase couponRewardUseCase, UserQueryPort userQueryPort,
                                            @Qualifier("couponClock") Clock clock) {
        this.rewardCodeQueryPort = rewardCodeQueryPort;
        this.rewardCodeCommandPort = rewardCodeCommandPort;
        this.registrationQueryPort = registrationQueryPort;
        this.registrationCommandPort = registrationCommandPort;
        this.couponRewardUseCase = couponRewardUseCase;
        this.userQueryPort = userQueryPort;
        this.clock = clock;
    }

    @Override
    public CodeRegistrationDTO register(Long userId, String code) {
        if (userQueryPort.findById(userId).getUserRole() != UserRole.CUSTOMER) {
            throw new UnauthorizedException(ErrorCode.REWARD_CODE_CUSTOMER_ONLY);
        }
        RewardCode rewardCode = rewardCodeQueryPort.findByCode(new RewardCodeText(code));
        if (rewardCode.getCodeType() != RewardCodeType.PROMOTION) {
            throw new InvalidRequestException(ErrorCode.REFERRAL_SIGNUP_ONLY);
        }
        // 응답을 받지 못해 다시 요청한 회원은 이후 코드가 중단되거나 소진됐더라도 기존 결과를 받는다.
        var previous = registrationQueryPort.find(userId, rewardCode.getId());
        if (previous.isPresent()) {
            Long couponId = registrationQueryPort.getIssuedCouponId(previous.get());
            return CodeRegistrationDTO.of(previous.get(), rewardCode.getCode(), false,
                    couponRewardUseCase.getRewardCoupon(userId, couponId));
        }
        return registerNew(userId, rewardCode);
    }

    private CodeRegistrationDTO registerNew(Long userId, RewardCode rewardCode) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        rewardCode.validateRegistrable(now);
        if (rewardCode.isIssuanceLimitReached()) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_LIMIT_REACHED);
        }
        var policy = couponRewardUseCase.getIssuablePolicy(rewardCode.getCouponPolicyId());
        // 잠금 순서: 쿠폰 정책 -> 회원 -> 코드 발급 수량. 이후 단계에서 실패하면 발급한 쿠폰도 함께 되돌린다.
        var issued = couponRewardUseCase.issueRewards(List.of(new IssueRewardCouponServiceRequest(userId,
                policy.policyId(), policy.versionNumber(), CouponIssueSource.PROMOTION,
                RewardIssueKey.promotion(rewardCode.getId())))).getFirst();
        if (issued.outcome() == RewardCouponOutcome.ALREADY_ISSUED) {
            // 회원 잠금을 기다리는 동안 같은 요청이 먼저 완료됐다. 한도를 다시 차감하지 않는다.
            return CodeRegistrationDTO.of(registrationQueryPort.getCommitted(userId, rewardCode.getId()),
                    rewardCode.getCode(), false, issued.coupon());
        }
        validateUnchanged(rewardCode, policy.policyId(), now);
        if (!rewardCodeCommandPort.tryIncreaseIssuedCount(rewardCode.getId())) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_LIMIT_REACHED);
        }
        CodeRegistration registration = CodeRegistration.promotion(rewardCode, userId, now);
        registrationCommandPort.savePromotion(registration, RewardGrant.issuedAtRegistration(registration,
                RewardRecipientRole.REGISTRANT, policy.policyId(), policy.versionNumber(),
                issued.coupon().memberCouponId(), now));
        return CodeRegistrationDTO.of(registration, rewardCode.getCode(), true, issued.coupon());
    }

    /** 쿠폰을 발급하는 동안 관리자가 코드를 중단하거나 설정을 바꿨으면, 바뀐 내용을 기준으로 등록을 거부한다. */
    private void validateUnchanged(RewardCode rewardCode, Long issuedPolicyId, LocalDateTime now) {
        String requestedCode = rewardCode.getCode();
        rewardCodeQueryPort.lockAndRefresh(rewardCode);
        if (!rewardCode.isSameReward(requestedCode, issuedPolicyId)) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_CHANGED);
        }
        rewardCode.validateRegistrable(now);
    }
}
