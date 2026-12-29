package com.magambell.server.supporters.app.service;

import com.magambell.server.supporters.app.port.in.SupportersCandidateUseCase;
import com.magambell.server.supporters.app.port.out.SupportersCandidateQueryPort;
import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SupportersCandidateService implements SupportersCandidateUseCase {

    private final SupportersCandidateQueryPort candidateQueryPort;

    @Override
    public Page<SupportersCandidateDTO> searchCandidates(String keyword, int page, int size) {
        return candidateQueryPort.searchCandidates(keyword, page, size);
    }
}
