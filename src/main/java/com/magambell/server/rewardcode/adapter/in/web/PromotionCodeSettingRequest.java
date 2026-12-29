package com.magambell.server.rewardcode.adapter.in.web;

import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeSettingServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.OffsetDateTime;

public record PromotionCodeSettingRequest(
        @Schema(description = "4~20자 영문·숫자. 대소문자를 구분하지 않으며 대문자로 저장", example = "WELCOME")
        @NotBlank(message = "코드를 입력해 주세요.")
        String code,
        @Schema(description = "코드를 등록한 회원에게 지급할 쿠폰 정책 ID. 반복 발급(REPEATABLE) 정책만 가능")
        @NotNull(message = "쿠폰 정책을 선택해 주세요.")
        @Positive(message = "쿠폰 정책 ID가 올바르지 않습니다.")
        Long couponPolicyId,
        @Schema(description = "등록 시작 시각(포함). 오프셋 필수. null이면 제한 없음", example = "2027-01-01T00:00:00+09:00")
        OffsetDateTime registrationStartsAt,
        @Schema(description = "등록 종료 시각(미포함). 오프셋 필수. null이면 제한 없음", example = "2027-02-01T00:00:00+09:00")
        OffsetDateTime registrationEndsAt,
        @Schema(description = "이 코드로 지급할 쿠폰의 전체 한도. null이면 제한 없음", example = "100")
        @Positive(message = "발급 한도는 1 이상이어야 합니다.")
        Integer issuanceLimit
) {
    public PromotionCodeSettingServiceRequest toService() {
        return new PromotionCodeSettingServiceRequest(code, couponPolicyId, KoreanTimeUtility.toUtc(registrationStartsAt),
                KoreanTimeUtility.toUtc(registrationEndsAt), issuanceLimit);
    }
}
