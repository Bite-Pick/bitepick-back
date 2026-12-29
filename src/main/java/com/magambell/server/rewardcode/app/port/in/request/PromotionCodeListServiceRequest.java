package com.magambell.server.rewardcode.app.port.in.request;

import java.time.LocalDateTime;

/** 등록 가능 기간이 UTC [periodFrom, periodTo)와 겹치는 코드를 찾는다. page와 size를 제외한 조건은 null이면 적용하지 않는다. */
public record PromotionCodeListServiceRequest(int page, int size, String keyword, Boolean active, Long couponPolicyId,
                                              LocalDateTime periodFrom, LocalDateTime periodTo) {
}
