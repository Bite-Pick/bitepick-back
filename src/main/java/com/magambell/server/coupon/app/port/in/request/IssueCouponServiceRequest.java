package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;

/** issueRequestKey는 수신자·출처 범위에서 하나의 보상 지급을 식별하며 재시도 시 그대로 사용한다. */
public record IssueCouponServiceRequest(Long userId, Long policyId, CouponIssueSource issueSource,
                                        String issueRequestKey) {

    public IssueCouponServiceRequest {
        if (userId == null || userId <= 0 || policyId == null || policyId <= 0 || issueSource == null
                || issueRequestKey == null || issueRequestKey.isBlank() || issueRequestKey.length() > 128
                || !issueRequestKey.equals(issueRequestKey.strip())) {
            throw new InvalidRequestException(ErrorCode.INVALID_MEMBER_COUPON);
        }
    }
}
