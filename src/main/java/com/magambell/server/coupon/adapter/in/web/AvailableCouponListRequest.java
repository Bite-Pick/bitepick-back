package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.coupon.app.port.in.request.AvailableCouponListServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AvailableCouponListRequest(
        @NotNull(message = "상품을 선택해 주세요.")
        @Positive(message = "상품 ID는 양수여야 합니다.")
        Long goodsId,
        @NotNull(message = "수량을 입력해 주세요.")
        @Positive(message = "수량은 1개 이상이어야 합니다.")
        Integer quantity,
        @Schema(description = "1부터 시작하는 페이지 번호. 생략 시 1")
        @Positive(message = "페이지 번호는 1 이상이어야 합니다.")
        Integer page,
        @Schema(description = "생략 시 20, 최대 100")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size
) {
    public AvailableCouponListRequest {
        page = page == null ? 1 : page;
        size = size == null ? 20 : size;
    }

    public AvailableCouponListServiceRequest toService() {
        return new AvailableCouponListServiceRequest(goodsId, quantity, page, size);
    }
}
