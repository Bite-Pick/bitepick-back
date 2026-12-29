package com.magambell.server.supporters.app.port.in;

import com.magambell.server.supporters.app.port.in.dto.SupportersMemberPerformanceDTO;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamPerformanceDTO;
import org.springframework.data.domain.Page;

/**
 * 현재 소속 회원의 개인 추천코드로 지급된 누적 보상 실적. 팀에 들어오기 전의 실적도 포함하고,
 * 지급 후 회수한 보상도 지급 횟수에서 빼지 않는다. page는 1부터 시작한다.
 */
public interface SupportersPerformanceUseCase {

    /** teamId가 null이면 활동 중인 모든 팀의 회원을 반환한다. */
    Page<SupportersMemberPerformanceDTO> getMemberPerformances(Long teamId, int page, int size);

    Page<SupportersTeamPerformanceDTO> getTeamPerformances(int page, int size);
}
