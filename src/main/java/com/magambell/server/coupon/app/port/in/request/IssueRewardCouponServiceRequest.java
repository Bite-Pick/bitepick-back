package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;

/** issueRequestKey는 지급 건·단계·대상을 식별하는 고정값이며 재시도 시 그대로 사용한다. */
public record IssueRewardCouponServiceRequest(Long userId, Long policyId, int policyVersionNumber,
                                              CouponIssueSource issueSource, String issueRequestKey) {
    public IssueRewardCouponServiceRequest {
        if (userId == null || userId <= 0 || policyId == null || policyId <= 0 || policyVersionNumber <= 0
                || (issueSource != CouponIssueSource.REFERRAL && issueSource != CouponIssueSource.PROMOTION)
                || issueRequestKey == null || issueRequestKey.isBlank() || issueRequestKey.length() > 128
                || !issueRequestKey.equals(issueRequestKey.strip())) {
            throw new InvalidRequestException(ErrorCode.INVALID_MEMBER_COUPON);
        }
    }
}
