package com.magambell.server.rewardcode.app.port.in;

import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeSettingServiceRequest;

public interface PromotionCodeManagementUseCase {

    PromotionCodeDTO create(PromotionCodeSettingServiceRequest request);

    /** 전체 설정을 교체한다. 한 번이라도 등록된 코드의 문자열과 쿠폰 정책은 바꿀 수 없다. */
    PromotionCodeDTO changeSetting(Long rewardCodeId, PromotionCodeSettingServiceRequest request);

    /** 신규 등록만 허용하거나 중단한다. 기존 등록 이력과 지급한 쿠폰은 유지한다. */
    PromotionCodeDTO changeStatus(Long rewardCodeId, boolean active);
}
