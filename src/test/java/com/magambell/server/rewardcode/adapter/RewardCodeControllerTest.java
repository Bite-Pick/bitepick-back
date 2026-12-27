package com.magambell.server.rewardcode.adapter;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PersonalRewardCodeDTO;
import com.magambell.server.user.domain.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RewardCodeController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class RewardCodeControllerTest {
    private static final String TOKEN = "Bearer reward-code-test";

    @Autowired private MockMvc mockMvc;
    @MockBean private PersonalRewardCodeUseCase personalRewardCodeUseCase;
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
