package com.magambell.server.coupon.domain.repository;

import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CouponPolicyVersionRepositoryCustom {

    /** 정책마다 최신 버전 하나를 조건과 비교해 최근 등록한 정책부터 반환한다. */
    Page<CouponPolicyVersion> searchLatestVersions(CouponPolicyListServiceRequest condition, Pageable pageable);

    List<CouponPolicyVersion> findLatestVersions(List<Long> policyIds);

    List<CouponPolicyVersion> findAllVersions(Long policyId);
}
