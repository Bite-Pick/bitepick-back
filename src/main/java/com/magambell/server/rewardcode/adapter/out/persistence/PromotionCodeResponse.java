package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record PromotionCodeResponse(
        String rewardCodeId,
        String code,
        @Schema(description = "신규 등록 허용 여부. 등록 기간이나 한도와는 별개")
        boolean active,
        LinkedCouponPolicyResponse couponPolicy,
        @Schema(description = "한국 시간 +09:00. null이면 제한 없음")
        OffsetDateTime registrationStartsAt,
        @Schema(description = "이 시각부터 등록 불가. 한국 시간 +09:00. null이면 제한 없음")
        OffsetDateTime registrationEndsAt,
        @Schema(description = "전체 발급 한도. null이면 제한 없음")
        Integer issuanceLimit,
        int issuedCount,
        @Schema(description = "잔여 수량. 한도가 없으면 null")
        Integer remainingCount,
        @Schema(description = "코드를 등록한 회원 수")
        long registrantCount,
        @Schema(description = "한국 시간 +09:00")
        OffsetDateTime createdAt
) {
    public static PromotionCodeResponse from(PromotionCodeDTO dto) {
        return new PromotionCodeResponse(dto.rewardCodeId().toString(), dto.code(), dto.active(),
                LinkedCouponPolicyResponse.from(dto.couponPolicy()),
                KoreanTimeUtility.fromUtc(dto.registrationStartsAt()), KoreanTimeUtility.fromUtc(dto.registrationEndsAt()),
                dto.issuanceLimit(), dto.issuedCount(), dto.remainingCount(), dto.registrantCount(),
                KoreanTimeUtility.fromServerTime(dto.createdAt()));
    }
}
