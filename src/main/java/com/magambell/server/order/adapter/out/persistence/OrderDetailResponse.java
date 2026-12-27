package com.magambell.server.order.adapter.out.persistence;

import com.magambell.server.order.domain.enums.OrderRefundStatus;
import com.magambell.server.order.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record OrderDetailResponse(
        String orderId,
        String orderGoodsId,
        OrderStatus orderStatus,
        String storeName,
        String storeAddress,
        String imageUrl,
        Integer quantity,
        @Schema(description = "쿠폰 할인 전 상품 주문 금액")
        Integer totalPrice,
        LocalDateTime pickupTime,
        String memo,
        LocalDateTime createdAt,
        String storeId,
        String reviewId,
        String payType,
        String easyPayProvider,
        @Schema(description = "쿠폰 할인액. 쿠폰을 사용하지 않았으면 0")
        Integer couponDiscountAmount,
        @Schema(description = "쿠폰 할인 후 고객 결제 금액")
        Integer paymentAmount,
        @Schema(description = "실제 환불이 확인된 금액. 환불 처리 중이면 0, 환불 대상이 아니거나 환불 기록이 없는 기존 주문이면 null")
        Integer refundAmount,
        @Schema(description = "환불 상태. 환불 대상이 아니거나 환불 기록이 없는 기존 주문이면 null")
        OrderRefundStatus refundStatus
) {

}
