package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public record MemberCouponResponse(
        String memberCouponId,
        String title,
        String description,
        CouponDiscountType discountType,
        int discountValue,
        Integer maximumDiscountAmount,
        int minimumOrderAmount,
        MemberCouponStatus status,
        @Schema(description = "한국 시간 및 +09:00 오프셋으로 제공하는 발급 시각")
        OffsetDateTime issuedAt,
        @Schema(description = "이 시각부터 사용 불가한 미포함 만료 상한. 한국 시간 +09:00")
        OffsetDateTime expiresAt,
        @Schema(description = "이 한국 날짜의 23:59까지 사용 가능하다고 표시할 만료일", example = "2026-01-03")
        LocalDate expiryDate
) {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static MemberCouponResponse from(MemberCouponDTO dto) {
        OffsetDateTime expiresAt = dto.expiresAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(SEOUL).toOffsetDateTime();
        return new MemberCouponResponse(dto.memberCouponId().toString(), dto.title(), dto.description(), dto.discountType(),
                dto.discountValue(), dto.maximumDiscountAmount(), dto.minimumOrderAmount(), dto.status(),
                dto.issuedAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(SEOUL).toOffsetDateTime(),
                expiresAt, expiresAt.toLocalDate().minusDays(1));
    }
}
