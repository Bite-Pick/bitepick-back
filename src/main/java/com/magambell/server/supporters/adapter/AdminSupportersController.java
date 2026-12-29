package com.magambell.server.supporters.adapter;

import com.magambell.server.common.PageQueryRequest;
import com.magambell.server.common.PageResponse;
import com.magambell.server.common.Response;
import com.magambell.server.common.swagger.BaseResponse;
import com.magambell.server.supporters.adapter.in.web.CreateSupportersTeamRequest;
import com.magambell.server.supporters.adapter.in.web.EditSupportersTeamRequest;
import com.magambell.server.supporters.adapter.in.web.MemberPerformanceRequest;
import com.magambell.server.supporters.adapter.in.web.SupportersKeywordRequest;
import com.magambell.server.supporters.adapter.out.persistence.SupportersCandidateResponse;
import com.magambell.server.supporters.adapter.out.persistence.SupportersMemberPerformanceResponse;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamPerformanceResponse;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamResponse;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamSummaryResponse;
import com.magambell.server.supporters.app.port.in.SupportersCandidateUseCase;
import com.magambell.server.supporters.app.port.in.SupportersPerformanceUseCase;
import com.magambell.server.supporters.app.port.in.SupportersTeamUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin - Supporters", description = "관리자 서포터즈 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/supporters")
public class AdminSupportersController {

    private final SupportersCandidateUseCase supportersCandidateUseCase;
    private final SupportersTeamUseCase supportersTeamUseCase;
    private final SupportersPerformanceUseCase supportersPerformanceUseCase;

    @Operation(summary = "서포터즈로 선택할 고객 검색", description = "이름·닉네임·이메일·개인 추천코드로 검색합니다. 탈퇴했거나 이미 팀에 소속된 고객은 제외합니다.")
    @GetMapping("/candidates")
    public Response<PageResponse<SupportersCandidateResponse>> getCandidates(
            @ModelAttribute @Validated final SupportersKeywordRequest request) {
        return new Response<>(PageResponse.from(
                supportersCandidateUseCase.searchCandidates(request.keyword(), request.page(), request.size()),
                SupportersCandidateResponse::from));
    }

    @Operation(summary = "서포터즈 팀 등록", description = "등록 시각을 활동 시작 시각으로 기록합니다. 개인 추천코드가 없는 회원에게는 코드를 발급해 연결합니다.")
    @PostMapping("/teams")
    public Response<SupportersTeamResponse> createTeam(@RequestBody @Validated final CreateSupportersTeamRequest request) {
        return new Response<>(SupportersTeamResponse.from(
                supportersTeamUseCase.createTeam(request.name(), request.userIds())));
    }

    @Operation(summary = "서포터즈 팀 목록 조회", description = "활동 중인 팀을 최근 등록한 순서로 제공합니다. 검색어는 팀 이름에 적용합니다.")
    @GetMapping("/teams")
    public Response<PageResponse<SupportersTeamSummaryResponse>> getTeams(
            @ModelAttribute @Validated final SupportersKeywordRequest request) {
        return new Response<>(PageResponse.from(
                supportersTeamUseCase.searchTeams(request.keyword(), request.page(), request.size()),
                SupportersTeamSummaryResponse::from));
    }

    @Operation(summary = "서포터즈 팀 상세 조회", description = "현재 소속 회원과 개인 추천코드를 제공합니다. 종료된 팀은 조회할 수 없습니다.")
    @GetMapping("/teams/{teamId}")
    public Response<SupportersTeamResponse> getTeam(@PathVariable final Long teamId) {
        return new Response<>(SupportersTeamResponse.from(supportersTeamUseCase.getTeam(teamId)));
    }

    @Operation(summary = "서포터즈 팀 수정", description = "이름 변경과 회원 추가·제외를 함께 처리합니다. 다른 팀에 소속된 회원은 그 팀에서 먼저 제외해야 합니다. 제외해도 고객 계정·추천코드·쿠폰·추천 이력은 유지합니다.")
    @PatchMapping("/teams/{teamId}")
    public Response<SupportersTeamResponse> editTeam(@PathVariable final Long teamId,
                                                     @RequestBody @Validated final EditSupportersTeamRequest request) {
        return new Response<>(SupportersTeamResponse.from(supportersTeamUseCase.editTeam(teamId, request.toService())));
    }

    @Operation(summary = "서포터즈 팀 삭제", description = "삭제 시각을 활동 종료 시각으로 기록하고 조회에서 제외합니다. 소속 회원은 다른 팀에 다시 등록할 수 있습니다.")
    @DeleteMapping("/teams/{teamId}")
    public Response<BaseResponse> endTeam(@PathVariable final Long teamId) {
        supportersTeamUseCase.endTeam(teamId);
        return new Response<>();
    }

    @Operation(summary = "서포터즈 회원별 성과 조회", description = "현재 소속 회원의 개인 추천코드로 지급된 누적 1차·2차 보상 횟수를 제공합니다. 쿠폰 장수가 아닌 추천 건수이며, 팀 등록 전 실적을 포함하고 바이트픽 코드 실적은 제외합니다.")
    @GetMapping("/performance/members")
    public Response<PageResponse<SupportersMemberPerformanceResponse>> getMemberPerformances(
            @ModelAttribute @Validated final MemberPerformanceRequest request) {
        return new Response<>(PageResponse.from(
                supportersPerformanceUseCase.getMemberPerformances(request.teamId(), request.page(), request.size()),
                SupportersMemberPerformanceResponse::from));
    }

    @Operation(summary = "서포터즈 팀별 성과 조회", description = "활동 중인 팀별로 현재 소속 회원의 누적 1차·2차 보상 횟수 합계를 제공합니다.")
    @GetMapping("/performance/teams")
    public Response<PageResponse<SupportersTeamPerformanceResponse>> getTeamPerformances(
            @ModelAttribute @Validated final PageQueryRequest request) {
        return new Response<>(PageResponse.from(
                supportersPerformanceUseCase.getTeamPerformances(request.page(), request.size()),
                SupportersTeamPerformanceResponse::from));
    }
}
