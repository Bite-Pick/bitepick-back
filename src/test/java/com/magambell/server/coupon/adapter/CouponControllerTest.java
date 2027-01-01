package com.magambell.server.coupon.adapter;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.CouponOrderQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import com.magambell.server.coupon.app.port.in.dto.AvailableCouponDTO;
import com.magambell.server.coupon.app.port.in.dto.AvailableCouponPageDTO;
import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.AvailableCouponListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.LinkedMultiValueMap;

@WebMvcTest(CouponController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class CouponControllerTest {

    private static final String TOKEN = "Bearer coupon-test";
    // JavaScript가 정확히 표현할 수 있는 정수보다 큰 실제 크기의 ID
    private static final long GOODS_ID = 926725031122173952L;
    private static final long COUPON_ID = 926725031122173953L;

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private CouponQueryUseCase couponQueryUseCase;
    @MockBean
    private CouponOrderQueryUseCase couponOrderQueryUseCase;
    @MockBean
    private JwtService jwtService;

    @Test
    @DisplayName("인증된 고객 본인의 쿠폰을 기본 페이징으로 조회하고 한국 만료일을 응답한다")
    void getsOwnCouponsWithDefaultsAndKoreanExpiryDate() throws Exception {
        authenticate(UserRole.CUSTOMER);
        var coupon = new MemberCouponDTO(COUPON_ID, "1,000원 할인", "5,000원 이상 주문",
                CouponDiscountType.FIXED_AMOUNT, 1000, null, 5000, MemberCouponStatus.AVAILABLE,
                LocalDateTime.of(2026, 1, 1, 3, 0), LocalDateTime.of(2026, 1, 3, 15, 0));
        given(couponQueryUseCase.getMemberCoupons(any(), eq(42L)))
                .willReturn(new MemberCouponPageDTO(List.of(coupon), 1, 20, 1, 1, false));

        mockMvc.perform(get("/api/v1/coupon").header("Authorization", TOKEN).param("userId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coupons[0].memberCouponId").isString())
                .andExpect(jsonPath("$.data.coupons[0].memberCouponId").value("926725031122173953"))
                .andExpect(jsonPath("$.data.coupons[0].issuedAt").value("2026-01-01T12:00:00+09:00"))
                .andExpect(jsonPath("$.data.coupons[0].expiresAt").value("2026-01-04T00:00:00+09:00"))
                .andExpect(jsonPath("$.data.coupons[0].expiryDate").value("2026-01-03"))
                .andExpect(jsonPath("$.data.coupons[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false));

        verify(couponQueryUseCase).getMemberCoupons(new MemberCouponListServiceRequest(1, 20, null), 42L);
    }

    @Test
    @DisplayName("상태와 페이지 조건을 전달하고 빈 페이지도 정상 응답한다")
    void acceptsStatusAndPagination() throws Exception {
        authenticate(UserRole.CUSTOMER);
        given(couponQueryUseCase.getMemberCoupons(any(), eq(42L)))
                .willReturn(new MemberCouponPageDTO(List.of(), 2, 10, 0, 0, false));

        mockMvc.perform(get("/api/v1/coupon").header("Authorization", TOKEN)
                        .param("status", "EXPIRED").param("page", "2").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coupons").isEmpty());
        verify(couponQueryUseCase).getMemberCoupons(
                new MemberCouponListServiceRequest(2, 10, MemberCouponStatus.EXPIRED), 42L);
    }

    @ParameterizedTest
    @CsvSource({"page,0", "page,-1", "page,abc", "size,0", "size,101", "status,UNKNOWN"})
    @DisplayName("잘못된 조회 조건은 400으로 거부한다")
    void rejectsInvalidQuery(String parameter, String value) throws Exception {
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(get("/api/v1/coupon").header("Authorization", TOKEN).param(parameter, value))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(couponQueryUseCase);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("사장님·관리자의 쿠폰 조회를 차단한다")
    void rejectsNonCustomer(UserRole role) throws Exception {
        authenticate(role);
        mockMvc.perform(get("/api/v1/coupon").header("Authorization", TOKEN))
                .andExpect(status().isForbidden());
        verifyNoInteractions(couponQueryUseCase);
    }

    @Test
    @DisplayName("인증되지 않은 요청은 차단한다")
    void rejectsAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/coupon")).andExpect(status().isForbidden());
        verifyNoInteractions(couponQueryUseCase);
    }

    @Test
    @DisplayName("주문별 쿠폰 목록은 인증 회원 ID와 상품·수량을 전달하고 예상 할인액을 응답한다")
    void getsAvailableCouponsForAuthenticatedCustomer() throws Exception {
        authenticate(UserRole.CUSTOMER);
        var coupon = new MemberCouponDTO(COUPON_ID, "1,000원 할인", "5,000원 이상 주문",
                CouponDiscountType.FIXED_AMOUNT, 1000, null, 5000, MemberCouponStatus.AVAILABLE,
                LocalDateTime.of(2026, 1, 1, 3, 0), LocalDateTime.of(2026, 1, 3, 15, 0));
        var amounts = new CouponDiscountResult(10000, 1000, 9000, 1000, 0);
        given(couponOrderQueryUseCase.getAvailableCoupons(any(), eq(42L)))
                .willReturn(new AvailableCouponPageDTO(GOODS_ID, 2, 5000, 10000,
                        List.of(new AvailableCouponDTO(coupon, amounts)), 1, 20, 1, 1, false));

        mockMvc.perform(get("/api/v1/coupon/available").header("Authorization", TOKEN)
                        .param("goodsId", "926725031122173952").param("quantity", "2")
                        .param("userId", "999").param("unitPrice", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitPrice").value(5000))
                .andExpect(jsonPath("$.data.orderAmount").value(10000))
                .andExpect(jsonPath("$.data.goodsId").isString())
                .andExpect(jsonPath("$.data.goodsId").value("926725031122173952"))
                .andExpect(jsonPath("$.data.coupons[0].coupon.memberCouponId").isString())
                .andExpect(jsonPath("$.data.coupons[0].coupon.memberCouponId").value("926725031122173953"))
                .andExpect(jsonPath("$.data.coupons[0].discountAmount").value(1000))
                .andExpect(jsonPath("$.data.coupons[0].paymentAmount").value(9000));
        verify(couponOrderQueryUseCase).getAvailableCoupons(new AvailableCouponListServiceRequest(GOODS_ID, 2, 1, 20), 42L);
    }

    @Test
    @DisplayName("선택 쿠폰의 견적과 쿠폰을 선택하지 않은 견적을 조회한다")
    void getsSelectedAndUndiscountedQuote() throws Exception {
        authenticate(UserRole.CUSTOMER);
        given(couponOrderQueryUseCase.getQuote(new CouponQuoteServiceRequest(GOODS_ID, 1, COUPON_ID), 42L))
                .willReturn(new CouponQuoteDTO(GOODS_ID, 1, 5000, COUPON_ID,
                        new CouponDiscountResult(5000, 1000, 4000, 1000, 0)));
        given(couponOrderQueryUseCase.getQuote(new CouponQuoteServiceRequest(GOODS_ID, 1, null), 42L))
                .willReturn(new CouponQuoteDTO(GOODS_ID, 1, 5000, null, CouponDiscountResult.withoutCoupon(5000)));

        mockMvc.perform(get("/api/v1/coupon/quote").header("Authorization", TOKEN)
                        .param("goodsId", "926725031122173952").param("quantity", "1")
                        .param("memberCouponId", "926725031122173953"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.goodsId").isString())
                .andExpect(jsonPath("$.data.goodsId").value("926725031122173952"))
                .andExpect(jsonPath("$.data.memberCouponId").isString())
                .andExpect(jsonPath("$.data.memberCouponId").value("926725031122173953"))
                .andExpect(jsonPath("$.data.orderAmount").value(5000))
                .andExpect(jsonPath("$.data.discountAmount").value(1000))
                .andExpect(jsonPath("$.data.paymentAmount").value(4000));
        mockMvc.perform(get("/api/v1/coupon/quote").header("Authorization", TOKEN)
                        .param("goodsId", "926725031122173952").param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.goodsId").isString())
                .andExpect(jsonPath("$.data.goodsId").value("926725031122173952"))
                .andExpect(jsonPath("$.data.memberCouponId").value(nullValue()))
                .andExpect(jsonPath("$.data.discountAmount").value(0))
                .andExpect(jsonPath("$.data.paymentAmount").value(5000));
    }

    @ParameterizedTest
    @CsvSource({"available,goodsId,0", "available,quantity,0", "available,page,0", "available,size,101",
            "quote,goodsId,-1", "quote,quantity,-1", "quote,memberCouponId,0"})
    @DisplayName("주문별 쿠폰 조회의 잘못된 ID·수량·페이지 조건은 400을 반환한다")
    void rejectsInvalidOrderCouponQuery(String endpoint, String parameter, String value) throws Exception {
        authenticate(UserRole.CUSTOMER);
        var parameters = new LinkedMultiValueMap<String, String>();
        parameters.set("goodsId", "11");
        parameters.set("quantity", "1");
        parameters.set(parameter, value);
        mockMvc.perform(get("/api/v1/coupon/" + endpoint).header("Authorization", TOKEN).params(parameters))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(couponOrderQueryUseCase);
    }

    @ParameterizedTest
    @CsvSource({"available", "quote"})
    @DisplayName("상품 또는 수량이 누락된 주문 쿠폰 조회는 400을 반환한다")
    void rejectsMissingOrderCondition(String endpoint) throws Exception {
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(get("/api/v1/coupon/" + endpoint).header("Authorization", TOKEN).param("goodsId", "11"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/coupon/" + endpoint).header("Authorization", TOKEN).param("quantity", "1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(couponOrderQueryUseCase);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("고객 외 계정은 주문별 쿠폰·견적 API를 호출할 수 없다")
    void rejectsNonCustomerForOrderQueries(UserRole role) throws Exception {
        authenticate(role);
        for (String endpoint : List.of("available", "quote")) {
            mockMvc.perform(get("/api/v1/coupon/" + endpoint).header("Authorization", TOKEN)
                            .param("goodsId", "11").param("quantity", "1"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(couponOrderQueryUseCase);
    }

    @Test
    @DisplayName("주문별 쿠폰·견적 API는 인증되지 않은 요청을 차단한다")
    void rejectsAnonymousForOrderQueries() throws Exception {
        for (String endpoint : List.of("available", "quote")) {
            mockMvc.perform(get("/api/v1/coupon/" + endpoint).param("goodsId", "11").param("quantity", "1"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(couponOrderQueryUseCase);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
