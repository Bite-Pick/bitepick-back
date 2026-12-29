package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;

public interface CodeRegistrationQueryPort {

    Optional<CodeRegistration> find(Long registrantId, Long rewardCodeId);

    /** 동시에 처리된 요청이 방금 저장한 등록 이력을 읽는다. 이력이 있다는 것을 이미 확인했을 때만 호출한다. */
    CodeRegistration getCommitted(Long registrantId, Long rewardCodeId);

    Long getIssuedCouponId(CodeRegistration promotionRegistration);

    /** 코드 ID별 등록 회원 수. 등록 회원이 없는 코드는 포함하지 않는다. */
    Map<Long, Long> countRegistrants(List<Long> rewardCodeIds);

    /** 최근 등록부터 반환한다. page는 1부터 시작한다. */
    Page<PromotionCodeRegistrationDTO> findPromotionRegistrations(Long rewardCodeId, int page, int size);
}
