package com.magambell.server.order.app.port.out.response;

import com.magambell.server.order.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record OrderStoreListDTO(
        Long orderId,
        OrderStatus orderStatus,
        LocalDateTime createdAt,
        LocalDateTime pickupTime,
        String memo,
        Integer quantity,
        @Schema(description = "쿠폰 할인 전 상품 주문 금액")
        Integer totalPrice,
        String phoneNumber,
        String goodsName,
        @Schema(description = "쿠폰 할인액. 쿠폰을 사용하지 않았으면 0")
        Integer couponDiscountAmount,
        @Schema(description = "쿠폰 할인 후 고객 결제 금액")
        Integer paymentAmount,
        @Schema(description = "쿠폰 할인액 중 플랫폼 부담액")
        Integer platformDiscountAmount,
        @Schema(description = "쿠폰 할인액 중 매장 부담액")
        Integer storeDiscountAmount
) {
    public String getOrderId() {
        return String.valueOf(orderId);
    }

}
