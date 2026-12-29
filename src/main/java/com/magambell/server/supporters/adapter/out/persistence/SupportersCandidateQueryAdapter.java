package com.magambell.server.supporters.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.supporters.app.port.out.SupportersCandidateQueryPort;
import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import com.magambell.server.supporters.domain.repository.SupportersMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Adapter
@RequiredArgsConstructor
public class SupportersCandidateQueryAdapter implements SupportersCandidateQueryPort {

    private final SupportersMemberRepository memberRepository;

    @Override
    public Page<SupportersCandidateDTO> searchCandidates(String keyword, int page, int size) {
        return memberRepository.searchCandidates(keyword, PageRequest.of(page - 1, size));
    }
}
