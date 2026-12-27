package com.magambell.server.order.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDateTime;

public record CreateOrderRequest(
        @NotNull(message = "상품을 선택해 주세요.")
        @Positive(message = "상품 ID는 양수여야 합니다.")
        Long goodsId,

        @NotNull(message = "주문 개수를 입력해 주세요.")
        @Positive(message = "주문 개수는 1개 이상 이어야 합니다.")
        Integer quantity,

        @Schema(description = "쿠폰 적용 전 상품 판매가 × 수량. 쿠폰 할인 후 금액을 보내지 않습니다.")
        @NotNull(message = "주문 금액을 입력해 주세요.")
        @PositiveOrZero(message = "주문 금액은 0원 이상 이어야 합니다.")
        Integer totalPrice,

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss[.SSS][XXX][X]")
        @NotNull(message = "픽업시간을 설정해 주세요.")
        LocalDateTime pickupTime,

        @Schema(description = "주문 메모 (선택사항)", nullable = true, example = "빨리 주세요")
        String memo,

        @Schema(description = "적용할 보유 쿠폰 ID. 생략 시 기존 쿠폰 미사용 주문으로 처리", nullable = true)
        @Positive(message = "보유 쿠폰 ID는 양수여야 합니다.")
        Long memberCouponId
) {
    public CreateOrderRequest(Long goodsId, Integer quantity, Integer totalPrice, LocalDateTime pickupTime, String memo) {
        this(goodsId, quantity, totalPrice, pickupTime, memo, null);
    }

    public CreateOrderServiceRequest toServiceRequest() {
        return new CreateOrderServiceRequest(goodsId, quantity, totalPrice, pickupTime, memo, memberCouponId);
    }
}
