package com.magambell.server.rewardcode.app.port.in.request;

import java.time.LocalDateTime;

/** 시각은 UTC이며 등록 기간과 발급 한도의 null은 제한 없음을 뜻한다. */
public record PromotionCodeSettingServiceRequest(String code, Long couponPolicyId, LocalDateTime registrationStartsAt,
                                                 LocalDateTime registrationEndsAt, Integer issuanceLimit) {
}
