package com.magambell.server.rewardcode.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/**
 * 모든 개인 추천코드에 공통으로 적용하는 혜택 설정의 한 버전. 수정하지 않고 새 버전을 추가하며 가장 큰 버전을 적용한다.
 * 단계·대상별 쿠폰 정책이 null이면 해당 대상에게 지급하지 않는다.
 */
@Getter
@Entity
@Immutable
@Table(name = "referral_reward_setting", uniqueConstraints =
        @UniqueConstraint(name = "uk_referral_reward_setting_version", columnNames = "version_number"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReferralRewardSetting extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "referral_reward_setting_id")
    private Long id;

    @Column(nullable = false, updatable = false)
    private int versionNumber;

    // 친구 추천을 멈출 때는 false인 새 버전을 추가한다.
    @Column(nullable = false, updatable = false)
    private boolean enabled;

    @Column(updatable = false)
    private Long registrationInviterPolicyId;

    @Column(updatable = false)
    private Long registrationRegistrantPolicyId;

    @Column(updatable = false)
    private Long firstOrderInviterPolicyId;

    @Column(updatable = false)
    private Long firstOrderRegistrantPolicyId;

    @Builder
    private ReferralRewardSetting(int versionNumber, boolean enabled, Long registrationInviterPolicyId,
                                  Long registrationRegistrantPolicyId, Long firstOrderInviterPolicyId,
                                  Long firstOrderRegistrantPolicyId) {
        var policyIds = Stream.of(registrationInviterPolicyId, registrationRegistrantPolicyId,
                firstOrderInviterPolicyId, firstOrderRegistrantPolicyId).filter(Objects::nonNull).toList();
        if (versionNumber <= 0 || (enabled && policyIds.isEmpty()) || policyIds.stream().anyMatch(id -> id <= 0)) {
            throw new InvalidRequestException(ErrorCode.INVALID_REFERRAL_REWARD_SETTING);
        }
        this.versionNumber = versionNumber;
        this.enabled = enabled;
        this.registrationInviterPolicyId = registrationInviterPolicyId;
        this.registrationRegistrantPolicyId = registrationRegistrantPolicyId;
        this.firstOrderInviterPolicyId = firstOrderInviterPolicyId;
        this.firstOrderRegistrantPolicyId = firstOrderRegistrantPolicyId;
    }

    public List<Long> policyIds() {
        return Stream.of(registrationInviterPolicyId, registrationRegistrantPolicyId,
                firstOrderInviterPolicyId, firstOrderRegistrantPolicyId).filter(Objects::nonNull).distinct().toList();
    }

    /** 지급 대상이 아니면 null을 반환한다. */
    public Long policyIdFor(RewardStage stage, RewardRecipientRole role) {
        return switch (stage) {
            case REGISTRATION -> role == RewardRecipientRole.INVITER
                    ? registrationInviterPolicyId : registrationRegistrantPolicyId;
            case FIRST_ORDER -> role == RewardRecipientRole.INVITER
                    ? firstOrderInviterPolicyId : firstOrderRegistrantPolicyId;
        };
    }
}
