package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.supporters.app.port.out.SupportersPerformanceQueryPort;
import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.domain.repository.SupportersMemberRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class SupportersPerformanceQueryAdapter implements SupportersPerformanceQueryPort {

    private final SupportersMemberRepository memberRepository;

    @Override
    public Page<SupportersMemberSummaryDTO> findMembers(Long teamId, int page, int size) {
        return memberRepository.findMemberSummaries(teamId, PageRequest.of(page - 1, size));
    }

    @Override
    public Map<Long, RewardCountDTO> countByMember(List<Long> userIds) {
        return userIds.isEmpty() ? Map.of() : memberRepository.countRewardsByMember(userIds);
    }

    @Override
    public Map<Long, RewardCountDTO> countByTeam(List<Long> teamIds) {
        return teamIds.isEmpty() ? Map.of() : memberRepository.countRewardsByTeam(teamIds);
    }
}
