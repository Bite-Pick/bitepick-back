package com.magambell.server.rewardcode.adapter;

import com.magambell.server.common.PageQueryRequest;
import com.magambell.server.common.PageResponse;
import com.magambell.server.common.Response;
import com.magambell.server.rewardcode.adapter.in.web.ChangePromotionCodeStatusRequest;
import com.magambell.server.rewardcode.adapter.in.web.PromotionCodeListRequest;
import com.magambell.server.rewardcode.adapter.in.web.PromotionCodeSettingRequest;
import com.magambell.server.rewardcode.adapter.out.persistence.PromotionCodeRegistrationResponse;
import com.magambell.server.rewardcode.adapter.out.persistence.PromotionCodeResponse;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeManagementUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeQueryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin - Promotion Code", description = "관리자 바이트픽 발급 코드 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/promotion-codes")
public class AdminPromotionCodeController {

    private final PromotionCodeManagementUseCase promotionCodeManagementUseCase;
    private final PromotionCodeQueryUseCase promotionCodeQueryUseCase;

    @Operation(summary = "바이트픽 코드 생성", description = "활성 상태로 생성합니다. 발급 기간이 아직 시작되지 않은 쿠폰 정책도 미리 연결할 수 있습니다.")
    @PostMapping("")
    public Response<PromotionCodeResponse> create(@RequestBody @Validated final PromotionCodeSettingRequest request) {
        return new Response<>(PromotionCodeResponse.from(promotionCodeManagementUseCase.create(request.toService())));
    }

    @Operation(summary = "바이트픽 코드 설정 변경", description = "전체 설정을 교체하므로 바꾸지 않는 값도 함께 보내야 합니다. 등록 기간·한도를 생략하면 제한 없음으로 바뀝니다. 한도는 이미 발급한 수량보다 작게 줄일 수 없고, 한 번이라도 등록된 코드의 문자열과 쿠폰 정책은 바꿀 수 없습니다.")
    @PutMapping("/{rewardCodeId}")
    public Response<PromotionCodeResponse> changeSetting(@PathVariable final Long rewardCodeId,
                                                         @RequestBody @Validated final PromotionCodeSettingRequest request) {
        return new Response<>(PromotionCodeResponse.from(
                promotionCodeManagementUseCase.changeSetting(rewardCodeId, request.toService())));
    }

    @Operation(summary = "바이트픽 코드 활성화·중단", description = "신규 등록만 제어하며 기존 등록 이력과 지급한 쿠폰은 유지합니다.")
    @PatchMapping("/{rewardCodeId}/status")
    public Response<PromotionCodeResponse> changeStatus(@PathVariable final Long rewardCodeId,
                                                        @RequestBody @Validated final ChangePromotionCodeStatusRequest request) {
        return new Response<>(PromotionCodeResponse.from(
                promotionCodeManagementUseCase.changeStatus(rewardCodeId, request.active())));
    }

    @Operation(summary = "바이트픽 코드 목록 조회", description = "최근 생성한 코드부터 발급 현황과 함께 제공합니다. 개인 추천코드는 포함하지 않습니다.")
    @GetMapping("")
    public Response<PageResponse<PromotionCodeResponse>> getCodes(
            @ModelAttribute @Validated final PromotionCodeListRequest request) {
        return new Response<>(PageResponse.from(promotionCodeQueryUseCase.searchCodes(request.toService()),
                PromotionCodeResponse::from));
    }

    @Operation(summary = "바이트픽 코드 상세 조회", description = "기본 정보와 전체 한도·발급 수량·잔여 수량·등록 회원 수를 제공합니다.")
    @GetMapping("/{rewardCodeId}")
    public Response<PromotionCodeResponse> getCode(@PathVariable final Long rewardCodeId) {
        return new Response<>(PromotionCodeResponse.from(promotionCodeQueryUseCase.getCode(rewardCodeId)));
    }

    @Operation(summary = "바이트픽 코드 등록 이력 조회", description = "등록 회원과 지급한 쿠폰을 최근 등록부터 제공합니다.")
    @GetMapping("/{rewardCodeId}/registrations")
    public Response<PageResponse<PromotionCodeRegistrationResponse>> getRegistrations(
            @PathVariable final Long rewardCodeId, @ModelAttribute @Validated final PageQueryRequest request) {
        return new Response<>(PageResponse.from(
                promotionCodeQueryUseCase.getRegistrations(rewardCodeId, request.page(), request.size()),
                PromotionCodeRegistrationResponse::from));
    }
}
