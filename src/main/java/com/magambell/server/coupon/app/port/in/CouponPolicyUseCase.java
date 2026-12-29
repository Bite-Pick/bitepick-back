package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import java.util.List;
import org.springframework.data.domain.Page;

public interface CouponPolicyUseCase {

    CouponPolicyDTO createPolicy(CreateCouponPolicyServiceRequest request);

    CouponPolicyDTO revisePolicy(Long policyId, CouponPolicyTerms terms);

    CouponPolicyDTO getPolicy(Long policyId);

    CouponPolicyDTO getPolicyVersion(Long policyId, int versionNumber);

    /** 최신 버전 기준으로 정책을 검색한다. */
    Page<CouponPolicyDTO> searchPolicies(CouponPolicyListServiceRequest request);

    /** 여러 정책의 최신 버전을 한 번에 조회한다. 존재하지 않는 정책은 제외한다. */
    List<CouponPolicyDTO> getPolicies(List<Long> policyIds);

    List<CouponPolicyDTO> getPolicyVersions(Long policyId);

    void changeIssuanceStatus(Long policyId, boolean enabled);
}
