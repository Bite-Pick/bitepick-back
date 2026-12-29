package com.magambell.server.rewardcode.app.port.in;

import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.app.port.out.response.PromotionCodeRegistrationDTO;
import org.springframework.data.domain.Page;

public interface PromotionCodeQueryUseCase {

    Page<PromotionCodeDTO> searchCodes(PromotionCodeListServiceRequest request);

    PromotionCodeDTO getCode(Long rewardCodeId);

    /** 최근 등록부터 반환한다. page는 1부터 시작한다. */
    Page<PromotionCodeRegistrationDTO> getRegistrations(Long rewardCodeId, int page, int size);
}
