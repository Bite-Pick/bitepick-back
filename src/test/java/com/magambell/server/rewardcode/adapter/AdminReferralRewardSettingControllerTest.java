package com.magambell.server.rewardcode.adapter;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.rewardcode.app.port.in.ReferralRewardSettingUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.ReferralRewardSettingDTO;
import com.magambell.server.rewardcode.app.port.in.request.CreateReferralRewardSettingServiceRequest;
import com.magambell.server.user.domain.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminReferralRewardSettingController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class AdminReferralRewardSettingControllerTest {

    private static final String PATH = "/api/v1/admin/referral-reward-settings";
    private static final String TOKEN = "Bearer admin-test";

    @Autowired private MockMvc mockMvc;
    @MockBean private ReferralRewardSettingUseCase settingUseCase;
    @MockBean private JwtService jwtService;

    @Test
    @DisplayName("생략한 대상은 지급하지 않는 설정으로 전달하고 응답에도 null로 표시한다")
    void createsVersion() throws Exception {
        authenticate(UserRole.ADMIN);
        var policy = new CouponPolicyDTO(5L, 1L, 1, true, CouponIssuanceMode.REPEATABLE, terms().build(), null);
        given(settingUseCase.createVersion(any()))
                .willReturn(new ReferralRewardSettingDTO(3, true, null, policy, null, null, null));

        mockMvc.perform(post(PATH).header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"registrationReward\":{\"friendPolicyId\":\"5\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(3))
                .andExpect(jsonPath("$.data.registrationReward.friendPolicy.policyId").value("5"))
                .andExpect(jsonPath("$.data.registrationReward.friendPolicy.title").value("신규 고객 할인"))
                .andExpect(jsonPath("$.data.registrationReward.inviterPolicy").isEmpty());
        verify(settingUseCase).createVersion(new CreateReferralRewardSettingServiceRequest(true, null, 5L, null, null));
    }

    @Test
    @DisplayName("운영 여부를 생략한 요청과 관리자가 아닌 요청을 거부한다")
    void rejectsInvalidRequests() throws Exception {
        authenticate(UserRole.ADMIN);
        mockMvc.perform(post(PATH).header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(get(PATH + "/current").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(settingUseCase);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
