package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record CouponPolicyResponse(
        String policyId,
        @Schema(description = "이 응답의 조건이 속한 버전")
        int versionNumber,
        @Schema(description = "정책의 신규 발급 허용 여부. 버전과 관계없이 정책 전체에 적용")
        boolean issuanceEnabled,
        CouponIssuanceMode issuanceMode,
        String title,
        String description,
        CouponDiscountType discountType,
        int discountValue,
        Integer maximumDiscountAmount,
        int minimumOrderAmount,
        CouponValidityType validityType,
        LocalDate fixedExpiryDate,
        Integer validityDays,
        @Schema(description = "한국 시간 +09:00. null이면 제한 없음")
        OffsetDateTime issuanceStartsAt,
        @Schema(description = "이 시각부터 발급 불가. 한국 시간 +09:00. null이면 제한 없음")
        OffsetDateTime issuanceEndsAt,
        CouponCostBearer costBearer,
        int platformSharePercent,
        int storeSharePercent,
        @Schema(description = "이 버전을 등록한 시각. 한국 시간 +09:00")
        OffsetDateTime versionCreatedAt
) {
    public static CouponPolicyResponse from(CouponPolicyDTO dto) {
        var terms = dto.terms();
        return new CouponPolicyResponse(dto.policyId().toString(), dto.versionNumber(), dto.issuanceEnabled(),
                dto.issuanceMode(), terms.getTitle(), terms.getDescription(), terms.getDiscountType(),
                terms.getDiscountValue(), terms.getMaximumDiscountAmount(), terms.getMinimumOrderAmount(),
                terms.getValidityType(), terms.getFixedExpiryDate(), terms.getValidityDays(),
                KoreanTimeUtility.fromUtc(terms.getIssuanceStartsAt()), KoreanTimeUtility.fromUtc(terms.getIssuanceEndsAt()),
                terms.getCostBearer(), terms.getPlatformSharePercent(), terms.getStoreSharePercent(),
                KoreanTimeUtility.fromServerTime(dto.versionCreatedAt()));
    }
}
