package com.magambell.server.rewardcode.app.port.out;

import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import java.util.Optional;
import org.springframework.data.domain.Page;

public interface ReferralQueryPort {

    boolean existsByInvitee(Long inviteeId);

    /** 추천 방향과 관계없이 두 회원 사이의 관계를 확인한다. */
    boolean existsBetween(Long firstMemberId, Long secondMemberId);

    /** 가장 최근 버전의 혜택 설정. 중단된 버전도 그대로 반환한다. */
    Optional<ReferralRewardSetting> findLatestSetting();

    Optional<ReferralRewardSetting> findSetting(int versionNumber);

    /** 최신 버전부터 반환한다. page는 1부터 시작한다. */
    Page<ReferralRewardSetting> findSettings(int page, int size);
}
