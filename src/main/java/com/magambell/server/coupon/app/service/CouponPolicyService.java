package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponPolicyCommandPort;
import com.magambell.server.coupon.app.port.out.CouponPolicyQueryPort;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
    public Page<CouponPolicyDTO> searchPolicies(CouponPolicyListServiceRequest request) {
        return policyQueryPort.searchLatestVersions(request).map(CouponPolicyDTO::from);
    }

    @Override
    public List<CouponPolicyDTO> getPolicies(List<Long> policyIds) {
        return policyIds.isEmpty() ? List.of()
                : policyQueryPort.findLatestVersions(policyIds).stream().map(CouponPolicyDTO::from).toList();
    }

    @Override
    public List<CouponPolicyDTO> getPolicyVersions(Long policyId) {
        validatePolicyId(policyId);
        policyQueryPort.findById(policyId);
        return policyQueryPort.findAllVersions(policyId).stream().map(CouponPolicyDTO::from).toList();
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
