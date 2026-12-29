package com.magambell.server.rewardcode.app.port.in;

import com.magambell.server.rewardcode.app.port.in.dto.ReferralRewardSettingDTO;
import com.magambell.server.rewardcode.app.port.in.request.CreateReferralRewardSettingServiceRequest;
import org.springframework.data.domain.Page;

public interface ReferralRewardSettingUseCase {

    /** 새 버전을 추가한다. 이미 등록된 추천 건의 보상은 바뀌지 않는다. */
    ReferralRewardSettingDTO createVersion(CreateReferralRewardSettingServiceRequest request);

    ReferralRewardSettingDTO getCurrent();

    ReferralRewardSettingDTO getVersion(int versionNumber);

    /** 최신 버전부터 반환한다. page는 1부터 시작한다. */
    Page<ReferralRewardSettingDTO> getVersions(int page, int size);
}
