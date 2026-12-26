package com.magambell.server.coupon.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.security.CustomUserDetails;
import com.magambell.server.coupon.adapter.in.web.MemberCouponListRequest;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponListResponse;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Coupon", description = "Coupon API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/coupon")
public class CouponController {

    private final CouponQueryUseCase couponQueryUseCase;

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "내 보유 쿠폰 조회", description = "발급 시각·쿠폰 ID 내림차순. 배치 전에도 현재 시각으로 만료를 판정합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = MemberCouponListResponse.class)))
    @GetMapping("")
    public Response<MemberCouponListResponse> getMemberCoupons(
            @ModelAttribute @Validated final MemberCouponListRequest request,
            @AuthenticationPrincipal final CustomUserDetails userDetails) {
        return new Response<>(MemberCouponListResponse.from(
                couponQueryUseCase.getMemberCoupons(request.toService(), userDetails.userId())));
    }
}
