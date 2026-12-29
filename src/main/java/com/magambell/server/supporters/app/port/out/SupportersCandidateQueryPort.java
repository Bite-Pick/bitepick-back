package com.magambell.server.supporters.app.port.out;

import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import org.springframework.data.domain.Page;

public interface SupportersCandidateQueryPort {

    Page<SupportersCandidateDTO> searchCandidates(String keyword, int page, int size);
}
