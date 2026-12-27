package com.magambell.server.order.app.port.out.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonGetter;
import com.magambell.server.order.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

public record OrderListDTO(
        Long orderId,
        OrderStatus orderStatus,
        LocalDateTime createdAt,
        LocalDateTime completedAt,
        String memo,
        Long storeId,
        String storeName,
        Set<String> imageUrls,
        List<OrderGoodsInfo> goodsList,
        Set<Long> reviewIds,
        String payType,
        String easyPayProvider,
        Double latitude,
        Double longitude,
        LocalDateTime pickupTime,
        String address,
        Integer discount,
        Boolean isReviewWritten,
        @Schema(description = "쿠폰 할인 전 상품 주문 금액")
        Integer totalPrice,
        @Schema(description = "쿠폰 할인액. 쿠폰을 사용하지 않았으면 0")
        Integer couponDiscountAmount,
        @Schema(description = "쿠폰 할인 후 고객 결제 금액")
        Integer paymentAmount
) {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public OrderListDTO {
        imageUrls = imageUrls == null ? Set.of() : imageUrls;
        goodsList = goodsList == null ? List.of() : goodsList;
        reviewIds = reviewIds == null ? Set.of() : reviewIds;
    }
    public record OrderGoodsInfo(
            Long orderGoodsId,
            String goodsName,
            Integer quantity,
            Integer salePrice
    ) {
        public String getOrderGoodsId() {
            return String.valueOf(orderGoodsId);
        }
    }

    // 내부 값은 UTC로 유지하고 손님 주문 목록 JSON 응답에서만 한국 시간으로 표현한다.
    @JsonGetter("completedAt")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    public OffsetDateTime getCompletedAt() {
        return completedAt == null ? null
                : completedAt.atOffset(ZoneOffset.UTC).atZoneSameInstant(SEOUL).toOffsetDateTime();
    }

    public String getOrderId() {
        return String.valueOf(orderId);
    }

    public String getStoreId() {
        return String.valueOf(storeId);
    }

    public List<String> getReviewIds() {
        return reviewIds.stream()
                .map(String::valueOf)
                .toList();
    }
}
