package com.magambell.server.coupon.app.port.out;

import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import java.util.List;
import org.springframework.data.domain.Page;

public interface CouponPolicyQueryPort {

    CouponPolicy findById(Long policyId);

    CouponPolicy findByIdForUpdate(Long policyId);

    CouponPolicy findByIdForIssuance(Long policyId);

    CouponPolicyVersion findVersion(Long policyId, int versionNumber);

    Page<CouponPolicyVersion> searchLatestVersions(CouponPolicyListServiceRequest request);

    /** 존재하지 않는 정책은 결과에서 제외한다. */
    List<CouponPolicyVersion> findLatestVersions(List<Long> policyIds);

    /** 최신 버전부터 반환한다. */
    List<CouponPolicyVersion> findAllVersions(Long policyId);

    CouponPolicyVersion findVersionForIssuance(Long policyId, int versionNumber);
}
