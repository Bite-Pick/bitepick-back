package com.magambell.server.rewardcode.adapter;

import com.magambell.server.common.PageQueryRequest;
import com.magambell.server.common.PageResponse;
import com.magambell.server.common.Response;
import com.magambell.server.rewardcode.adapter.in.web.CreateReferralRewardSettingRequest;
import com.magambell.server.rewardcode.adapter.out.persistence.ReferralRewardSettingResponse;
import com.magambell.server.rewardcode.app.port.in.ReferralRewardSettingUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin - Referral Reward Setting", description = "관리자 친구 추천 혜택 설정 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/referral-reward-settings")
public class AdminReferralRewardSettingController {

    private final ReferralRewardSettingUseCase settingUseCase;

    @Operation(summary = "친구 추천 혜택 설정 변경", description = "전체 설정을 받아 새 버전을 추가하고, 이후 등록되는 추천 건부터 적용합니다. 운영을 허용하려면 연결한 쿠폰 정책이 모두 반복 발급(REPEATABLE)이고 지금 발급할 수 있어야 합니다.")
    @PostMapping("")
    public Response<ReferralRewardSettingResponse> createVersion(
            @RequestBody @Validated final CreateReferralRewardSettingRequest request) {
        return new Response<>(ReferralRewardSettingResponse.from(settingUseCase.createVersion(request.toService())));
    }

    @Operation(summary = "현재 친구 추천 혜택 설정 조회", description = "아직 설정이 없으면 400과 REFERRAL_REWARD_SETTING_NOT_FOUND 코드로 응답합니다.")
    @GetMapping("/current")
    public Response<ReferralRewardSettingResponse> getCurrent() {
        return new Response<>(ReferralRewardSettingResponse.from(settingUseCase.getCurrent()));
    }

    @Operation(summary = "친구 추천 혜택 설정 이력 조회", description = "최신 버전부터 제공합니다.")
    @GetMapping("")
    public Response<PageResponse<ReferralRewardSettingResponse>> getVersions(
            @ModelAttribute @Validated final PageQueryRequest request) {
        return new Response<>(PageResponse.from(settingUseCase.getVersions(request.page(), request.size()),
                ReferralRewardSettingResponse::from));
    }

    @Operation(summary = "친구 추천 혜택 설정의 특정 버전 조회")
    @GetMapping("/{versionNumber}")
    public Response<ReferralRewardSettingResponse> getVersion(@PathVariable final int versionNumber) {
        return new Response<>(ReferralRewardSettingResponse.from(settingUseCase.getVersion(versionNumber)));
    }
}
