package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface RewardCodeRepositoryCustom {

    /** 바이트픽 코드만 최근 생성한 순서로 반환한다. */
    Page<RewardCode> searchPromotions(PromotionCodeListServiceRequest condition, Pageable pageable);
}
