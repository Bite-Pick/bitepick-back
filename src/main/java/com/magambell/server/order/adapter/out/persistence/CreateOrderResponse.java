package com.magambell.server.order.adapter.out.persistence;

import io.swagger.v3.oas.annotations.media.Schema;

public record CreateOrderResponse(
        String merchantUid,
        @Schema(description = "서버가 확정한 최종 결제액. 쿠폰 사용 시 할인 후 금액이며 PG 결제 요청에 사용")
        Integer totalAmount
) {
}
