package com.magambell.server.rewardcode.app.service;

import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeManagementUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeSettingServiceRequest;
import com.magambell.server.rewardcode.app.port.out.RewardCodeCommandPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class PromotionCodeManagementService implements PromotionCodeManagementUseCase {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final RewardCodeCommandPort rewardCodeCommandPort;
    private final CouponRewardUseCase couponRewardUseCase;
    private final CouponPolicyUseCase couponPolicyUseCase;

    @Override
    public PromotionCodeDTO create(PromotionCodeSettingServiceRequest request) {
        RewardCode rewardCode = RewardCode.promotion(new RewardCodeText(request.code()), request.couponPolicyId(),
                request.registrationStartsAt(), request.registrationEndsAt(), request.issuanceLimit());
        couponRewardUseCase.validateLinkable(request.couponPolicyId());
        return toDTO(rewardCodeCommandPort.savePromotion(rewardCode));
    }

    @Override
    public PromotionCodeDTO changeSetting(Long rewardCodeId, PromotionCodeSettingServiceRequest request) {
        // 회원의 등록 처리도 같은 행을 잠그므로, 잠금 이후의 발급 수량은 이 변경이 끝날 때까지 늘어나지 않는다.
        RewardCode rewardCode = rewardCodeQueryPort.findPromotionForUpdate(rewardCodeId);
        // 정책을 바꾸지 않으면, 발급이 중단된 정책의 코드도 기간과 한도를 조정할 수 있어야 한다.
        if (!Objects.equals(rewardCode.getCouponPolicyId(), request.couponPolicyId())) {
            couponRewardUseCase.validateLinkable(request.couponPolicyId());
        }
        rewardCode.changeSetting(new RewardCodeText(request.code()), request.couponPolicyId(),
                request.registrationStartsAt(), request.registrationEndsAt(), request.issuanceLimit());
        return toDTO(rewardCodeCommandPort.savePromotion(rewardCode));
    }

    @Override
    public PromotionCodeDTO changeStatus(Long rewardCodeId, boolean active) {
        RewardCode rewardCode = rewardCodeQueryPort.findPromotionForUpdate(rewardCodeId);
        if (active) {
            rewardCode.activate();
        } else {
            rewardCode.deactivate();
        }
        return toDTO(rewardCodeCommandPort.savePromotion(rewardCode));
    }

    private PromotionCodeDTO toDTO(RewardCode rewardCode) {
        return PromotionCodeDTO.of(rewardCode, couponPolicyUseCase.getPolicy(rewardCode.getCouponPolicyId()));
    }
}
