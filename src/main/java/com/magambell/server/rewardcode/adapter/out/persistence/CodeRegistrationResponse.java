package com.magambell.server.rewardcode.adapter.out.persistence;

import com.magambell.server.coupon.adapter.out.persistence.MemberCouponResponse;
import com.magambell.server.rewardcode.app.port.in.dto.CodeRegistrationDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public record CodeRegistrationResponse(
        String registrationId,
        String code,
        @Schema(description = "한국 시간 및 +09:00 오프셋으로 제공하는 등록 시각")
        OffsetDateTime registeredAt,
        @Schema(description = "이번 요청으로 등록했으면 true. 이미 등록한 코드여서 기존 결과를 반환했으면 false")
        boolean newlyRegistered,
        MemberCouponResponse coupon
) {
    public static CodeRegistrationResponse from(CodeRegistrationDTO dto) {
        return new CodeRegistrationResponse(dto.registrationId().toString(), dto.code(),
                dto.registeredAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Seoul")).toOffsetDateTime(),
                dto.newlyRegistered(), MemberCouponResponse.from(dto.coupon()));
    }
}
