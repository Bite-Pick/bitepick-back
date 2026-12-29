package com.magambell.server.supporters.adapter;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.supporters.app.port.in.SupportersCandidateUseCase;
import com.magambell.server.supporters.app.port.in.SupportersPerformanceUseCase;
import com.magambell.server.supporters.app.port.in.SupportersTeamUseCase;
import com.magambell.server.supporters.app.port.in.dto.SupportersMemberPerformanceDTO;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamDTO;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamPerformanceDTO;
import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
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

@WebMvcTest(AdminSupportersController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class AdminSupportersControllerTest {

    private static final String PATH = "/api/v1/admin/supporters";
    private static final String TOKEN = "Bearer admin-test";
    private static final long LARGE_ID = 612345678901234567L;
    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

    @Autowired private MockMvc mockMvc;
    @MockBean private SupportersCandidateUseCase candidateUseCase;
    @MockBean private SupportersTeamUseCase teamUseCase;
    @MockBean private SupportersPerformanceUseCase performanceUseCase;
    @MockBean private JwtService jwtService;

    @Test
    @DisplayName("팀 수정은 생략한 항목을 변경하지 않는 요청으로 전달하고 현재 구성을 응답한다")
    void editsTeam() throws Exception {
        authenticate(UserRole.ADMIN);
        given(teamUseCase.editTeam(any(), any())).willReturn(new SupportersTeamDTO(7L, "A팀", STARTED_AT,
                List.of(new SupportersTeamMemberDTO(LARGE_ID, "kim", null, "kim@example.com", "AB2CD3EF", UserStatus.ACTIVE))));

        mockMvc.perform(patch(PATH + "/teams/7").header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addUserIds\":[\"" + LARGE_ID + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.teamId").value("7"))
                .andExpect(jsonPath("$.data.startedAt").value("2026-01-01T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.members[0].userId").value(String.valueOf(LARGE_ID)))
                .andExpect(jsonPath("$.data.members[0].personalCode").value("AB2CD3EF"));
        verify(teamUseCase).editTeam(7L, new EditSupportersTeamServiceRequest(null, Set.of(LARGE_ID), Set.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\" \",\"userIds\":[1]}", "{\"name\":\"A팀\"}", "{\"name\":\"A팀\",\"userIds\":[]}",
            "{\"name\":\"A팀\",\"userIds\":[null]}"})
    @DisplayName("팀 이름이나 회원이 없는 등록 요청은 거부한다")
    void rejectsInvalidTeam(String body) throws Exception {
        authenticate(UserRole.ADMIN);
        mockMvc.perform(post(PATH + "/teams").header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(teamUseCase);
    }

    @Test
    @DisplayName("회원별 성과는 회원·코드·팀과 단계별 횟수를 제공한다")
    void getsMemberPerformances() throws Exception {
        authenticate(UserRole.ADMIN);
        given(performanceUseCase.getMemberPerformances(7L, 1, 20)).willReturn(new PageImpl<>(List.of(
                new SupportersMemberPerformanceDTO(new SupportersMemberSummaryDTO(LARGE_ID, "kim", UserStatus.ACTIVE,
                        "AB2CD3EF", 7L, "A팀"), new RewardCountDTO(5, 2)))));

        mockMvc.perform(get(PATH + "/performance/members").header("Authorization", TOKEN).param("teamId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].userId").value(String.valueOf(LARGE_ID)))
                .andExpect(jsonPath("$.data.content[0].name").value("kim"))
                .andExpect(jsonPath("$.data.content[0].personalCode").value("AB2CD3EF"))
                .andExpect(jsonPath("$.data.content[0].teamName").value("A팀"))
                .andExpect(jsonPath("$.data.content[0].firstRewardCount").value(5))
                .andExpect(jsonPath("$.data.content[0].secondRewardCount").value(2));
    }

    @Test
    @DisplayName("팀별 성과는 팀과 단계별 합계를 제공하고 페이지 크기를 제한한다")
    void getsTeamPerformances() throws Exception {
        authenticate(UserRole.ADMIN);
        given(performanceUseCase.getTeamPerformances(2, 10)).willReturn(new PageImpl<>(List.of(
                new SupportersTeamPerformanceDTO(new SupportersTeamSummaryDTO(7L, "A팀", STARTED_AT, 2), new RewardCountDTO(8, 3)))));

        mockMvc.perform(get(PATH + "/performance/teams").header("Authorization", TOKEN).param("page", "2").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].teamName").value("A팀"))
                .andExpect(jsonPath("$.data.content[0].firstRewardCount").value(8))
                .andExpect(jsonPath("$.data.content[0].secondRewardCount").value(3));
        mockMvc.perform(get(PATH + "/performance/teams").header("Authorization", TOKEN).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("관리자가 아니면 고객 정보와 성과를 조회하거나 팀을 변경할 수 없다")
    void rejectsOtherRoles() throws Exception {
        authenticate(UserRole.CUSTOMER);
        mockMvc.perform(get(PATH + "/candidates").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        mockMvc.perform(get(PATH + "/performance/members").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        mockMvc.perform(delete(PATH + "/teams/7").header("Authorization", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(candidateUseCase, teamUseCase, performanceUseCase);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
