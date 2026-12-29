package com.magambell.server.coupon.adapter.in.web;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record CouponPolicyTermsRequest(
        @NotBlank(message = "쿠폰 제목을 입력해 주세요.")
        @Size(max = 100, message = "쿠폰 제목은 100자 이하여야 합니다.")
        String title,
        @Schema(description = "생략하면 빈 설명으로 저장")
        @Size(max = 1000, message = "쿠폰 설명은 1000자 이하여야 합니다.")
        String description,
        @NotNull(message = "할인 방식을 선택해 주세요.")
        CouponDiscountType discountType,
        @Schema(description = "정액이면 할인 금액(원), 정률이면 할인율(1~100)", example = "1000")
        @NotNull(message = "할인 값을 입력해 주세요.")
        @Positive(message = "할인 값은 1 이상이어야 합니다.")
        Integer discountValue,
        @Schema(description = "정률 할인에서만 필수. 정액 할인이면 입력하지 않는다.")
        Integer maximumDiscountAmount,
        @NotNull(message = "최소 주문 금액을 입력해 주세요.")
        @PositiveOrZero(message = "최소 주문 금액은 0 이상이어야 합니다.")
        Integer minimumOrderAmount,
        @NotNull(message = "사용 기한 방식을 선택해 주세요.")
        CouponValidityType validityType,
        @Schema(description = "FIXED_DATE일 때만 필수. 이 한국 날짜의 끝까지 사용 가능", example = "2027-01-31")
        LocalDate fixedExpiryDate,
        @Schema(description = "DAYS_AFTER_ISSUE일 때만 필수. 발급일을 제외하고 N일 후의 끝까지 사용 가능", example = "30")
        Integer validityDays,
        @Schema(description = "발급 시작 시각(포함). 오프셋 필수. 생략하면 제한 없음", example = "2027-01-01T00:00:00+09:00")
        OffsetDateTime issuanceStartsAt,
        @Schema(description = "발급 종료 시각(미포함). 오프셋 필수. 생략하면 제한 없음", example = "2027-02-01T00:00:00+09:00")
        OffsetDateTime issuanceEndsAt,
        @NotNull(message = "비용 부담 방식을 선택해 주세요.")
        CouponCostBearer costBearer,
        @Schema(description = "플랫폼 부담률. 매장 부담률과의 합이 100", example = "100")
        @NotNull(message = "플랫폼 부담률을 입력해 주세요.")
        Integer platformSharePercent,
        @Schema(description = "매장 부담률", example = "0")
        @NotNull(message = "매장 부담률을 입력해 주세요.")
        Integer storeSharePercent
) {
    public CouponPolicyTerms toTerms() {
        return CouponPolicyTerms.builder()
                .title(title)
                .description(description == null ? "" : description)
                .discountType(discountType)
                .discountValue(discountValue)
                .maximumDiscountAmount(maximumDiscountAmount)
                .minimumOrderAmount(minimumOrderAmount)
                .validityType(validityType)
                .fixedExpiryDate(fixedExpiryDate)
                .validityDays(validityDays)
                .issuanceStartsAt(KoreanTimeUtility.toUtc(issuanceStartsAt))
                .issuanceEndsAt(KoreanTimeUtility.toUtc(issuanceEndsAt))
                .costBearer(costBearer)
                .platformSharePercent(platformSharePercent)
                .storeSharePercent(storeSharePercent)
                .build();
    }
}
