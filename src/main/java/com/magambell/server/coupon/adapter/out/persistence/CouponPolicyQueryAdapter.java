package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponPolicyQueryPort;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.repository.CouponPolicyRepository;
import com.magambell.server.coupon.domain.repository.CouponPolicyVersionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class CouponPolicyQueryAdapter implements CouponPolicyQueryPort {

    private final CouponPolicyRepository policyRepository;
    private final CouponPolicyVersionRepository versionRepository;
    private final EntityManager entityManager;

    @Override
    public CouponPolicy findById(Long policyId) {
        return policyRepository.findById(policyId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.COUPON_POLICY_NOT_FOUND));
    }

    @Override
    public CouponPolicy findByIdForUpdate(Long policyId) {
        entityManager.flush();
        CouponPolicy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.COUPON_POLICY_NOT_FOUND));
        entityManager.refresh(policy, LockModeType.PESSIMISTIC_WRITE);
        return policy;
    }

    @Override
    public CouponPolicy findByIdForIssuance(Long policyId) {
        entityManager.flush();
        CouponPolicy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.COUPON_POLICY_NOT_FOUND));
        // 상위 트랜잭션에서 이미 조회한 정책도 잠금 획득 시점의 상태로 갱신한다.
        entityManager.refresh(policy, LockModeType.PESSIMISTIC_READ);
        return policy;
    }

    @Override
    public CouponPolicyVersion findVersion(Long policyId, int versionNumber) {
        return versionRepository.findByPolicyIdAndVersionNumber(policyId, versionNumber)
                .orElseThrow(() -> new NotFoundException(ErrorCode.COUPON_POLICY_VERSION_NOT_FOUND));
    }

    @Override
    public Page<CouponPolicyVersion> searchLatestVersions(CouponPolicyListServiceRequest request) {
        return versionRepository.searchLatestVersions(request, PageRequest.of(request.page() - 1, request.size()));
    }

    @Override
    public List<CouponPolicyVersion> findLatestVersions(List<Long> policyIds) {
        return versionRepository.findLatestVersions(policyIds);
    }

    @Override
    public List<CouponPolicyVersion> findAllVersions(Long policyId) {
        return versionRepository.findAllVersions(policyId);
    }

    @Override
    public CouponPolicyVersion findVersionForIssuance(Long policyId, int versionNumber) {
        return versionRepository.findVersionForIssuance(policyId, versionNumber)
                .orElseThrow(() -> new NotFoundException(ErrorCode.COUPON_POLICY_VERSION_NOT_FOUND));
    }
}
