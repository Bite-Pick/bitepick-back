package com.magambell.server.supporters.app.port.out;

import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;

public interface SupportersPerformanceQueryPort {

    /** teamId가 null이면 모든 팀의 회원을 팀별로 모아 반환한다. page는 1부터 시작한다. */
    Page<SupportersMemberSummaryDTO> findMembers(Long teamId, int page, int size);

    /** 회원 ID별 실적. 실적이 없는 회원은 포함하지 않는다. */
    Map<Long, RewardCountDTO> countByMember(List<Long> userIds);

    /** 팀 ID별 현재 소속 회원의 실적 합계. 실적이 없는 팀은 포함하지 않는다. */
    Map<Long, RewardCountDTO> countByTeam(List<Long> teamIds);
}
