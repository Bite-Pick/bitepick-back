package com.magambell.server.order.adapter.out.persistence;

import com.magambell.server.payment.app.port.out.response.SalesAmountDetailDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record OrderStoreSalesSummaryResponse(
        @Schema(description = "전체 고객 결제 금액 합계(쿠폰 할인 후)")
        Long totalAmount,
        Long totalOrderCount,
        @Schema(description = "이번 달 고객 결제 금액 합계(쿠폰 할인 후)")
        Long monthlyAmount,
        Long monthlyOrderCount,
        LocalDate monthStartDate,
        LocalDateTime firstSoldAt,
        LocalDateTime calculatedAt,
        @Schema(description = "전체 매출의 주문 금액과 쿠폰 할인 부담 내역")
        SalesAmountDetailDTO totalDetail,
        @Schema(description = "이번 달 매출의 주문 금액과 쿠폰 할인 부담 내역")
        SalesAmountDetailDTO monthlyDetail
) {
}
