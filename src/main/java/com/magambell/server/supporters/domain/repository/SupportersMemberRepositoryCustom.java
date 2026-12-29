package com.magambell.server.supporters.domain.repository;

import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SupportersMemberRepositoryCustom {

    /** 이름·닉네임·이메일·개인 추천코드에서 검색해 최근 가입한 고객부터 반환한다. */
    Page<SupportersCandidateDTO> searchCandidates(String keyword, Pageable pageable);

    /** 팀에 추가한 순서로 반환한다. */
    List<SupportersTeamMemberDTO> findTeamMembers(Long teamId);

    /** 최근 등록한 팀부터, 팀 안에서는 추가한 순서로 반환한다. teamId가 null이면 모든 팀이 대상이다. */
    Page<SupportersMemberSummaryDTO> findMemberSummaries(Long teamId, Pageable pageable);

    /** 회원의 개인 추천코드로 보상이 지급된 추천 건수. 실적이 없는 회원은 포함하지 않는다. */
    Map<Long, RewardCountDTO> countRewardsByMember(List<Long> userIds);

    /** 팀의 현재 소속 회원 실적을 합한 추천 건수. 실적이 없는 팀은 포함하지 않는다. */
    Map<Long, RewardCountDTO> countRewardsByTeam(List<Long> teamIds);
}
