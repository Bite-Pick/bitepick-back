package com.magambell.server.supporters.app.port.in;

import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import org.springframework.data.domain.Page;

public interface SupportersCandidateUseCase {

    /** 어느 팀에도 소속되지 않은 활성 고객을 검색한다. keyword가 null이면 전체를 반환하며, page는 1부터 시작한다. */
    Page<SupportersCandidateDTO> searchCandidates(String keyword, int page, int size);
}
