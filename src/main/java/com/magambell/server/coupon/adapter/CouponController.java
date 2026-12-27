package com.magambell.server.coupon.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.security.CustomUserDetails;
import com.magambell.server.coupon.adapter.in.web.MemberCouponListRequest;
import com.magambell.server.coupon.adapter.in.web.AvailableCouponListRequest;
import com.magambell.server.coupon.adapter.in.web.CouponQuoteRequest;
import com.magambell.server.coupon.adapter.out.persistence.AvailableCouponListResponse;
import com.magambell.server.coupon.adapter.out.persistence.CouponQuoteResponse;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponListResponse;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.CouponOrderQueryUseCase;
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
    private final CouponOrderQueryUseCase couponOrderQueryUseCase;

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

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "주문별 사용 가능 쿠폰 조회", description = "서버의 상품 판매가와 수량으로 예상 할인액을 계산합니다. 정률 할인은 반올림하며, 할인액이 0원이거나 주문액 이상인 쿠폰은 제외합니다. 쿠폰을 예약하지 않습니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = AvailableCouponListResponse.class)))
    @GetMapping("/available")
    public Response<AvailableCouponListResponse> getAvailableCoupons(
            @ModelAttribute @Validated final AvailableCouponListRequest request,
            @AuthenticationPrincipal final CustomUserDetails userDetails) {
        return new Response<>(AvailableCouponListResponse.from(
                couponOrderQueryUseCase.getAvailableCoupons(request.toService(), userDetails.userId())));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "선택 쿠폰의 주문 예상 금액 조회", description = "쿠폰 ID를 생략하면 미적용 금액을 조회합니다. 금액·쿠폰은 주문 생성 시 다시 검증하며, 이 조회는 주문·예약을 생성하지 않습니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = CouponQuoteResponse.class)))
    @GetMapping("/quote")
    public Response<CouponQuoteResponse> getQuote(
            @ModelAttribute @Validated final CouponQuoteRequest request,
            @AuthenticationPrincipal final CustomUserDetails userDetails) {
        return new Response<>(CouponQuoteResponse.from(
                couponOrderQueryUseCase.getQuote(request.toService(), userDetails.userId())));
    }
}
