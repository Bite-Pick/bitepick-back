package com.magambell.server.rewardcode.adapter;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.CodeRegistrationDTO;
import com.magambell.server.rewardcode.app.port.in.dto.PersonalRewardCodeDTO;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RewardCodeController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class RewardCodeControllerTest {
    private static final String TOKEN = "Bearer reward-code-test";

    @Autowired private MockMvc mockMvc;
    @MockBean private PersonalRewardCodeUseCase personalRewardCodeUseCase;
    @MockBean private PromotionCodeRegistrationUseCase promotionCodeRegistrationUseCase;
    @MockBean private JwtService jwtService;

    @Test
    @DisplayName("로그인한 고객 본인의 추천코드를 조회하며 요청의 회원 ID는 사용하지 않는다")
    void getsOwnCode() throws Exception {
        authenticate(UserRole.CUSTOMER);
        given(personalRewardCodeUseCase.getMyCode(42L)).willReturn(new PersonalRewardCodeDTO("AB2CD3EF"));

        mockMvc.perform(get("/api/v1/reward-code/me").header("Authorization", TOKEN).param("userId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("AB2CD3EF"));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("고객이 아닌 계정의 조회를 거부한다")
    void rejectsNonCustomer(UserRole role) throws Exception {
        authenticate(role);
        mockMvc.perform(get("/api/v1/reward-code/me").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(personalRewardCodeUseCase);
    }

    @Test
    @DisplayName("바이트픽 코드를 등록하고 지급된 쿠폰과 한국 등록 시각을 응답한다")
    void registersPromotionCode() throws Exception {
        authenticate(UserRole.CUSTOMER);
        var registeredAt = LocalDateTime.of(2026, 1, 1, 3, 0);
        var coupon = new MemberCouponDTO(926725031122173953L, "1,000원 할인", "",
                CouponDiscountType.FIXED_AMOUNT, 1000, null, 5000, MemberCouponStatus.AVAILABLE, registeredAt, LocalDateTime.of(2026, 1, 3, 15, 0));
        given(promotionCodeRegistrationUseCase.register(42L, "welcome"))
                .willReturn(new CodeRegistrationDTO(926725031122173954L, "WELCOME", registeredAt, true, coupon));

        mockMvc.perform(post("/api/v1/reward-code/registrations").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"welcome\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationId").isString())
                .andExpect(jsonPath("$.data.registrationId").value("926725031122173954"))
                .andExpect(jsonPath("$.data.code").value("WELCOME"))
                .andExpect(jsonPath("$.data.registeredAt").value("2026-01-01T12:00:00+09:00"))
                .andExpect(jsonPath("$.data.newlyRegistered").value(true))
                .andExpect(jsonPath("$.data.coupon.memberCouponId").isString())
                .andExpect(jsonPath("$.data.coupon.memberCouponId").value("926725031122173953"))
                .andExpect(jsonPath("$.data.coupon.expiryDate").value("2026-01-03"));
    }

    @Test
    @DisplayName("빈 코드와 고객이 아닌 계정의 등록을 거부한다")
    void rejectsInvalidRegistration() throws Exception {
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/reward-code/registrations").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\" \"}"))
                .andExpect(status().isBadRequest());
        authenticate(UserRole.OWNER);
        mockMvc.perform(post("/api/v1/reward-code/registrations").header("Authorization", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"WELCOME\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(promotionCodeRegistrationUseCase);
    }

    @Test
    @DisplayName("로그인하지 않은 조회를 거부한다")
    void rejectsAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/reward-code/me")).andExpect(status().is4xxClientError());
        verifyNoInteractions(personalRewardCodeUseCase);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
