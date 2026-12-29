package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record CouponPolicyListRequest(
        @Schema(description = "1부터 시작하는 페이지 번호. 생략 시 1", example = "1")
        @Positive(message = "페이지 번호는 1 이상이어야 합니다.")
        Integer page,
        @Schema(description = "페이지 크기. 생략 시 20, 최대 100", example = "20")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size,
        @Schema(description = "최신 버전의 제목에 포함된 검색어")
        String keyword,
        @Schema(description = "신규 발급 허용 여부. 생략 시 전체")
        Boolean issuanceEnabled,
        @Schema(description = "발급 방식. 보상에 연결할 정책을 찾을 때는 REPEATABLE")
        CouponIssuanceMode issuanceMode,
        CouponDiscountType discountType,
        CouponCostBearer costBearer
) {
    public CouponPolicyListRequest {
        page = page == null ? 1 : page;
        size = size == null ? 20 : size;
    }

    public CouponPolicyListServiceRequest toService() {
        return new CouponPolicyListServiceRequest(page, size, keyword == null || keyword.isBlank() ? null : keyword.strip(),
                issuanceEnabled, issuanceMode, discountType, costBearer);
    }
}
