package com.magambell.server.auth.adapter.in.web;

import com.magambell.server.auth.app.port.in.request.SocialLoginServiceRequest;
import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.user.domain.enums.SignupSource;
import com.magambell.server.user.domain.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SocialLoginRequest(
        @NotNull(message = "잘못된 형식 입니다.")
        ProviderType providerType,

        @NotBlank(message = "인증번호를 입력해 주세요.")
        String authCode,

        String name,

        String nickName,

        String phoneNumber,

        UserRole userRole,

        SignupSource signupSource,

        String signupSourceDetail,

        @Schema(description = "신규 고객 가입 시 선택 입력하는 친구 추천코드. 대소문자를 구분하지 않습니다. 등록할 수 없는 코드이면 가입하지 않고 오류를 반환합니다. 기존 회원 로그인에서는 무시합니다.")
        String referralCode
) {
    public SocialLoginServiceRequest toServiceRequest() {
        return new SocialLoginServiceRequest(providerType, authCode, name, nickName, phoneNumber, userRole,
                signupSource, signupSourceDetail, referralCode);
    }
}
