package com.magambell.server.rewardcode.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.security.CustomUserDetails;
import com.magambell.server.rewardcode.adapter.out.persistence.PersonalRewardCodeResponse;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reward Code", description = "추천·프로모션 코드 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reward-code")
public class RewardCodeController {

    private final PersonalRewardCodeUseCase personalRewardCodeUseCase;

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "내 개인 추천코드 조회", description = "아직 코드가 없는 기존 고객이면 발급해 반환합니다. 이후에는 항상 같은 코드를 반환합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = PersonalRewardCodeResponse.class)))
    @GetMapping("/me")
    public Response<PersonalRewardCodeResponse> getMyCode(@AuthenticationPrincipal final CustomUserDetails userDetails) {
        return new Response<>(PersonalRewardCodeResponse.from(personalRewardCodeUseCase.getMyCode(userDetails.userId())));
    }
}
