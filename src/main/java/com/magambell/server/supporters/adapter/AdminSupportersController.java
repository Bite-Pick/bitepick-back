package com.magambell.server.supporters.adapter;

import com.magambell.server.common.PageResponse;
import com.magambell.server.common.Response;
import com.magambell.server.supporters.adapter.in.web.SupportersKeywordRequest;
import com.magambell.server.supporters.adapter.out.persistence.SupportersCandidateResponse;
import com.magambell.server.supporters.app.port.in.SupportersCandidateUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin - Supporters", description = "관리자 서포터즈 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/supporters")
public class AdminSupportersController {

    private final SupportersCandidateUseCase supportersCandidateUseCase;

    @Operation(summary = "서포터즈로 선택할 고객 검색", description = "이름·닉네임·이메일·개인 추천코드로 검색합니다. 탈퇴했거나 이미 팀에 소속된 고객은 제외합니다.")
    @GetMapping("/candidates")
    public Response<PageResponse<SupportersCandidateResponse>> getCandidates(
            @ModelAttribute @Validated final SupportersKeywordRequest request) {
        return new Response<>(PageResponse.from(
                supportersCandidateUseCase.searchCandidates(request.keyword(), request.page(), request.size()),
                SupportersCandidateResponse::from));
    }
}
