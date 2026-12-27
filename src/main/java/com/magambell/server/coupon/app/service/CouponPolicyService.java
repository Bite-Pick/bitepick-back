package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponPolicyCommandPort;
import com.magambell.server.coupon.app.port.out.CouponPolicyQueryPort;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CouponPolicyService implements CouponPolicyUseCase {

    private final CouponPolicyQueryPort policyQueryPort;
    private final CouponPolicyCommandPort policyCommandPort;

    @Override
    @Transactional
    public CouponPolicyDTO createPolicy(CreateCouponPolicyServiceRequest request) {
        if (request == null || request.terms() == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
        }
        CouponPolicy policy = policyCommandPort.savePolicy(CouponPolicy.create(request.issuanceMode()));
        return CouponPolicyDTO.from(policyCommandPort.saveVersion(policy.createVersion(request.terms())));
    }

    @Override
    @Transactional
    public CouponPolicyDTO revisePolicy(Long policyId, CouponPolicyTerms terms) {
        validatePolicyId(policyId);
        CouponPolicy policy = policyQueryPort.findByIdForUpdate(policyId);
        return CouponPolicyDTO.from(policyCommandPort.saveVersion(policy.createVersion(terms)));
    }

    @Override
    public CouponPolicyDTO getPolicy(Long policyId) {
        validatePolicyId(policyId);
        CouponPolicy policy = policyQueryPort.findById(policyId);
        return CouponPolicyDTO.from(policyQueryPort.findVersion(policyId, policy.getLatestVersionNumber()));
    }

    @Override
    public CouponPolicyDTO getPolicyVersion(Long policyId, int versionNumber) {
        validatePolicyId(policyId);
        if (versionNumber <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
        }
        return CouponPolicyDTO.from(policyQueryPort.findVersion(policyId, versionNumber));
    }

    @Override
    @Transactional
    public void changeIssuanceStatus(Long policyId, boolean enabled) {
        validatePolicyId(policyId);
        CouponPolicy policy = policyQueryPort.findByIdForUpdate(policyId);
        if (enabled) {
            policy.enableIssuance();
        } else {
            policy.stopIssuance();
        }
    }

    private void validatePolicyId(Long policyId) {
        if (policyId == null || policyId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
        }
    }
}
