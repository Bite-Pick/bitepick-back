package com.magambell.server.rewardcode.adapter;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeManagementUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeQueryUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeSettingServiceRequest;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminPromotionCodeController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class AdminPromotionCodeControllerTest {

    private static final String PATH = "/api/v1/admin/promotion-codes";
    private static final String TOKEN = "Bearer admin-test";

    @Autowired private MockMvc mockMvc;
    @MockBean private PromotionCodeManagementUseCase managementUseCase;
    @MockBean private PromotionCodeQueryUseCase queryUseCase;
    @MockBean private JwtService jwtService;

    @Test
    @DisplayName("한국 시간으로 받은 등록 기간을 UTC로 전달하고 발급 현황을 응답한다")
    void changesSetting() throws Exception {
        authenticate(UserRole.ADMIN);
        given(managementUseCase.changeSetting(anyLong(), any())).willReturn(code());

        mockMvc.perform(put(PATH + "/7").header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON).content("""
                        {"code":"welcome","couponPolicyId":"5","registrationEndsAt":"2026-01-02T00:00:00+09:00",
                         "issuanceLimit":10}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rewardCodeId").value("612345678901234567"))
                .andExpect(jsonPath("$.data.couponPolicy.policyId").value("5"))
                .andExpect(jsonPath("$.data.registrationStartsAt").isEmpty())
                .andExpect(jsonPath("$.data.registrationEndsAt").value("2026-01-02T00:00:00+09:00"))
                .andExpect(jsonPath("$.data.issuedCount").value(4))
                .andExpect(jsonPath("$.data.remainingCount").value(6))
                .andExpect(jsonPath("$.data.registrantCount").value(4));
        verify(managementUseCase).changeSetting(7L, new PromotionCodeSettingServiceRequest("welcome", 5L, null,
                LocalDateTime.of(2026, 1, 1, 15, 0), 10));
    }

    @Test
    @DisplayName("기간 검색은 한국 날짜의 하루 전체를 포함한다")
    void searchesByKoreanDates() throws Exception {
        authenticate(UserRole.ADMIN);
        given(queryUseCase.searchCodes(any())).willReturn(new PageImpl<>(List.of(code())));

        mockMvc.perform(get(PATH).header("Authorization", TOKEN).param("fromDate", "2026-01-01").param("toDate", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].code").value("WELCOME"));
        verify(queryUseCase).searchCodes(new PromotionCodeListServiceRequest(1, 20, null, null, null,
                LocalDateTime.of(2025, 12, 31, 15, 0), LocalDateTime.of(2026, 1, 31, 15, 0)));
    }

    @Test
    @DisplayName("시작일이 종료일보다 늦은 검색은 거부한다")
    void rejectsReversedPeriod() throws Exception {
        authenticate(UserRole.ADMIN);
        mockMvc.perform(get(PATH).header("Authorization", TOKEN).param("fromDate", "2026-02-01").param("toDate", "2026-01-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SEARCH_PERIOD"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"couponPolicyId\":5}", "{\"code\":\"WELCOME\"}",
            "{\"code\":\"WELCOME\",\"couponPolicyId\":5,\"issuanceLimit\":0}",
            "{\"code\":\"WELCOME\",\"couponPolicyId\":5,\"registrationEndsAt\":\"2026-01-02T00:00:00\"}"})
    @DisplayName("필수 값이 없거나 형식이 잘못된 설정은 거부한다")
    void rejectsInvalidSetting(String body) throws Exception {
        authenticate(UserRole.ADMIN);
        mockMvc.perform(put(PATH + "/7").header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(managementUseCase);
    }

    @Test
    @DisplayName("관리자가 아니면 코드를 변경하거나 등록 회원을 조회할 수 없다")
    void rejectsOtherRoles() throws Exception {
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(patch(PATH + "/7/status").header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isForbidden());
        mockMvc.perform(get(PATH + "/7/registrations").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(managementUseCase, queryUseCase);
    }

    private PromotionCodeDTO code() {
        var policy = new CouponPolicyDTO(5L, 1L, 1, true, CouponIssuanceMode.REPEATABLE, terms().build(), null);
        return new PromotionCodeDTO(612345678901234567L, "WELCOME", true, policy, null, LocalDateTime.of(2026, 1, 1, 15, 0),
                10, 4, 4, null);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
