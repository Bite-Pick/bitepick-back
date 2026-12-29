package com.magambell.server.rewardcode.app.service;

import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeQueryUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.app.port.out.CodeRegistrationQueryPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PromotionCodeQueryService implements PromotionCodeQueryUseCase {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final CodeRegistrationQueryPort registrationQueryPort;
    private final CouponPolicyUseCase couponPolicyUseCase;
    private final Clock clock;

    public PromotionCodeQueryService(RewardCodeQueryPort rewardCodeQueryPort,
                                     CodeRegistrationQueryPort registrationQueryPort,
                                     CouponPolicyUseCase couponPolicyUseCase, @Qualifier("couponClock") Clock clock) {
        this.rewardCodeQueryPort = rewardCodeQueryPort;
        this.registrationQueryPort = registrationQueryPort;
        this.couponPolicyUseCase = couponPolicyUseCase;
        this.clock = clock;
    }

    @Override
    public Page<PromotionCodeDTO> searchCodes(PromotionCodeListServiceRequest request) {
        Page<RewardCode> codes = rewardCodeQueryPort.searchPromotions(request);
        List<Long> policyIds = codes.stream().map(RewardCode::getCouponPolicyId).distinct().toList();
        Map<Long, CouponPolicyDTO> policies = couponPolicyUseCase.getPolicies(policyIds).stream()
                .collect(Collectors.toMap(CouponPolicyDTO::policyId, Function.identity()));
        Map<Long, Long> registrantCounts = registrationQueryPort.countRegistrants(
                codes.stream().map(RewardCode::getId).toList());
        return codes.map(code -> PromotionCodeDTO.of(code, policies.get(code.getCouponPolicyId()),
                registrantCounts.getOrDefault(code.getId(), 0L)));
    }

    @Override
    public PromotionCodeDTO getCode(Long rewardCodeId) {
        RewardCode code = rewardCodeQueryPort.findPromotion(rewardCodeId);
        return PromotionCodeDTO.of(code, couponPolicyUseCase.getPolicy(code.getCouponPolicyId()),
                registrationQueryPort.countRegistrants(List.of(rewardCodeId)).getOrDefault(rewardCodeId, 0L));
    }

    @Override
    public Page<PromotionCodeRegistrationDTO> getRegistrations(Long rewardCodeId, int page, int size) {
        rewardCodeQueryPort.findPromotion(rewardCodeId);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        return registrationQueryPort.findPromotionRegistrations(rewardCodeId, page, size)
                .map(registration -> registration.withCouponStatusAt(now));
    }
}
