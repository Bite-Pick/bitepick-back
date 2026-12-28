package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record MemberCouponListRequest(
        @Schema(description = "1부터 시작하는 페이지 번호. 생략 시 1", example = "1")
        @Positive(message = "페이지 번호는 1 이상이어야 합니다.")
        Integer page,
        @Schema(description = "페이지 크기. 생략 시 20, 최대 100", example = "20")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size,
        @Schema(description = "생략 시 회수된 쿠폰(REVOKED)을 제외한 전체 상태. AVAILABLE은 미사용·미만료 기준이며 주문별 조건 검증은 별도")
        MemberCouponStatus status
) {
    public MemberCouponListRequest {
        page = page == null ? 1 : page;
        size = size == null ? 20 : size;
    }

    public MemberCouponListServiceRequest toService() {
        return new MemberCouponListServiceRequest(page, size, status);
    }
}
