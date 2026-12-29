package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.util.Optional;
import org.springframework.data.domain.Page;

public interface RewardCodeQueryPort {

    Optional<RewardCode> findPersonalCode(Long ownerId);

    RewardCode findByCode(RewardCodeText code);

    /** 개인 추천코드의 ID이면 찾을 수 없는 것으로 처리한다. */
    RewardCode findPromotion(Long rewardCodeId);

    Page<RewardCode> searchPromotions(PromotionCodeListServiceRequest request);

    /** 바이트픽 코드를 잠그고 최신 상태로 읽는다. 개인 추천코드의 ID이면 찾을 수 없는 것으로 처리한다. */
    RewardCode findPromotionForUpdate(Long rewardCodeId);

    /** 이미 읽은 코드를 잠그고 최신 상태로 갱신한다. */
    void lockAndRefresh(RewardCode rewardCode);

    boolean exists(RewardCodeText code);
}
