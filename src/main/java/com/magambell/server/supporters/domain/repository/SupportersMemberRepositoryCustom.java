package com.magambell.server.supporters.domain.repository;

import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SupportersMemberRepositoryCustom {

    /** 이름·닉네임·이메일·개인 추천코드에서 검색해 최근 가입한 고객부터 반환한다. */
    Page<SupportersCandidateDTO> searchCandidates(String keyword, Pageable pageable);
}
