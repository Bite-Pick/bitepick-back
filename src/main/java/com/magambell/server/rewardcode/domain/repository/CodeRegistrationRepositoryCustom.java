package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CodeRegistrationRepositoryCustom {

    /** 등록 회원이 없는 코드는 결과에 포함하지 않는다. */
    Map<Long, Long> countRegistrants(List<Long> rewardCodeIds);

    Page<PromotionCodeRegistrationDTO> findPromotionRegistrations(Long rewardCodeId, Pageable pageable);
}
