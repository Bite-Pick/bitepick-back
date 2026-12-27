package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import java.util.Optional;

public interface CodeRegistrationQueryPort {

    Optional<CodeRegistration> find(Long registrantId, Long rewardCodeId);

    /** 동시에 처리된 요청이 방금 저장한 등록 이력을 읽는다. 이력이 있다는 것을 이미 확인했을 때만 호출한다. */
    CodeRegistration getCommitted(Long registrantId, Long rewardCodeId);

    Long getIssuedCouponId(CodeRegistration promotionRegistration);
}
