package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.rewardcode.app.port.in.ReferralRewardSettingUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.ReferralRewardSettingDTO;
import com.magambell.server.rewardcode.app.port.in.request.CreateReferralRewardSettingServiceRequest;
import com.magambell.server.rewardcode.app.port.out.ReferralQueryPort;
import com.magambell.server.rewardcode.app.port.out.ReferralRewardSettingCommandPort;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReferralRewardSettingService implements ReferralRewardSettingUseCase {

    private final ReferralQueryPort referralQueryPort;
    private final ReferralRewardSettingCommandPort settingCommandPort;
    private final CouponRewardUseCase couponRewardUseCase;
    private final CouponPolicyUseCase couponPolicyUseCase;

    @Override
    @Transactional
    public ReferralRewardSettingDTO createVersion(CreateReferralRewardSettingServiceRequest request) {
        // 운영을 중단할 때는 이미 발급할 수 없게 된 정책이 연결돼 있어도 저장할 수 있어야 한다.
        request.policyIds().forEach(request.enabled()
                ? couponRewardUseCase::getIssuablePolicy : couponPolicyUseCase::getPolicy);
        int nextVersion = referralQueryPort.findLatestSetting().map(ReferralRewardSetting::getVersionNumber).orElse(0) + 1;
        return toDTO(settingCommandPort.save(ReferralRewardSetting.builder()
                .versionNumber(nextVersion)
                .enabled(request.enabled())
                .registrationInviterPolicyId(request.registrationInviterPolicyId())
                .registrationRegistrantPolicyId(request.registrationFriendPolicyId())
                .firstOrderInviterPolicyId(request.firstOrderInviterPolicyId())
                .firstOrderRegistrantPolicyId(request.firstOrderFriendPolicyId())
                .build()));
    }

    @Override
    public ReferralRewardSettingDTO getCurrent() {
        return toDTO(referralQueryPort.findLatestSetting().orElseThrow(this::notFound));
    }

    @Override
    public ReferralRewardSettingDTO getVersion(int versionNumber) {
        return toDTO(referralQueryPort.findSetting(versionNumber).orElseThrow(this::notFound));
    }

    @Override
    public Page<ReferralRewardSettingDTO> getVersions(int page, int size) {
        Page<ReferralRewardSetting> settings = referralQueryPort.findSettings(page, size);
        Map<Long, CouponPolicyDTO> policies = findPolicies(settings.getContent());
        return settings.map(setting -> ReferralRewardSettingDTO.of(setting, policies));
    }

    private ReferralRewardSettingDTO toDTO(ReferralRewardSetting setting) {
        return ReferralRewardSettingDTO.of(setting, findPolicies(List.of(setting)));
    }

    private Map<Long, CouponPolicyDTO> findPolicies(List<ReferralRewardSetting> settings) {
        List<Long> policyIds = settings.stream().flatMap(setting -> setting.policyIds().stream()).distinct().toList();
        return couponPolicyUseCase.getPolicies(policyIds).stream()
                .collect(Collectors.toMap(CouponPolicyDTO::policyId, Function.identity()));
    }

    private NotFoundException notFound() {
        return new NotFoundException(ErrorCode.REFERRAL_REWARD_SETTING_NOT_FOUND);
    }
}
