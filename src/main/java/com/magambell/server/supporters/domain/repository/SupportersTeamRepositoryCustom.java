package com.magambell.server.supporters.domain.repository;

import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SupportersTeamRepositoryCustom {

    Page<SupportersTeamSummaryDTO> searchActiveTeams(String keyword, Pageable pageable);
}
