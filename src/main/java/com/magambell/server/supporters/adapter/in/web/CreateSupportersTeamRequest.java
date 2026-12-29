package com.magambell.server.supporters.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record CreateSupportersTeamRequest(
        @Schema(example = "아주대 A팀")
        @NotBlank(message = "팀 이름을 입력해 주세요.")
        @Size(max = 50, message = "팀 이름은 50자 이하여야 합니다.")
        String name,
        @Schema(description = "소속 고객의 회원 ID")
        @NotEmpty(message = "소속 회원을 선택해 주세요.")
        @Size(max = 100, message = "소속 회원은 한 번에 100명까지 선택할 수 있습니다.")
        Set<@NotNull(message = "회원 ID가 올바르지 않습니다.") Long> userIds
) {
}
