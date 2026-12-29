package com.magambell.server.coupon.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.swagger.BaseResponse;
import com.magambell.server.coupon.adapter.in.web.ChangeCouponIssuanceRequest;
import com.magambell.server.coupon.adapter.in.web.CouponPolicyTermsRequest;
import com.magambell.server.coupon.adapter.in.web.CreateCouponPolicyRequest;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyResponse;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin - Coupon Policy", description = "관리자 쿠폰 정책 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/coupon-policies")
public class AdminCouponPolicyController {

    private final CouponPolicyUseCase couponPolicyUseCase;

    @Operation(summary = "쿠폰 정책 등록", description = "첫 번째 버전으로 등록하며, 신규 발급이 허용된 상태로 시작합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = CouponPolicyResponse.class)))
    @PostMapping("")
    public Response<CouponPolicyResponse> createPolicy(@RequestBody @Validated final CreateCouponPolicyRequest request) {
        return new Response<>(CouponPolicyResponse.from(couponPolicyUseCase.createPolicy(request.toService())));
    }

    @Operation(summary = "쿠폰 정책 변경", description = "전체 조건을 받아 새 버전을 만듭니다. 이미 발급한 쿠폰과 지급을 약속한 추천 보상은 기존 버전을 유지합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = CouponPolicyResponse.class)))
    @PostMapping("/{policyId}/versions")
    public Response<CouponPolicyResponse> revisePolicy(@PathVariable final Long policyId,
                                                       @RequestBody @Validated final CouponPolicyTermsRequest request) {
        return new Response<>(CouponPolicyResponse.from(couponPolicyUseCase.revisePolicy(policyId, request.toTerms())));
    }

    @Operation(summary = "신규 발급 중단·재개", description = "이미 발급한 쿠폰의 사용과 지급을 약속한 2차 추천 보상에는 영향을 주지 않습니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = BaseResponse.class)))
    @PatchMapping("/{policyId}/issuance")
    public Response<BaseResponse> changeIssuance(@PathVariable final Long policyId,
                                                 @RequestBody @Validated final ChangeCouponIssuanceRequest request) {
        couponPolicyUseCase.changeIssuanceStatus(policyId, request.enabled());
        return new Response<>();
    }
}
