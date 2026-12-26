package com.magambell.server.coupon.adapter;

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
import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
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

@WebMvcTest(CouponController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class CouponControllerTest {

    private static final String TOKEN = "Bearer coupon-test";

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private CouponQueryUseCase couponQueryUseCase;
    @MockBean
    private JwtService jwtService;

    @Test
    @DisplayName("인증된 고객 본인의 쿠폰을 기본 페이징으로 조회하고 한국 만료일을 응답한다")
    void getsOwnCouponsWithDefaultsAndKoreanExpiryDate() throws Exception {
        authenticate(UserRole.CUSTOMER);
        var coupon = new MemberCouponDTO(123L, "1,000원 할인", "5,000원 이상 주문",
                CouponDiscountType.FIXED_AMOUNT, 1000, null, 5000, MemberCouponStatus.AVAILABLE,
                LocalDateTime.of(2026, 1, 1, 3, 0), LocalDateTime.of(2026, 1, 3, 15, 0));
        given(couponQueryUseCase.getMemberCoupons(any(), eq(42L)))
                .willReturn(new MemberCouponPageDTO(List.of(coupon), 1, 20, 1, 1, false));

        mockMvc.perform(get("/api/v1/coupon").header("Authorization", TOKEN).param("userId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coupons[0].memberCouponId").value(123))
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

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
