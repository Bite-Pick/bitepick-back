package com.magambell.server.rewardcode.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** 회원이 코드를 등록한 기록. 쿠폰 발급 이력과 별도로 남기며, 지급 결과는 RewardGrant가 관리한다. */
@Getter
@Entity
@Immutable
@Table(name = "code_registration", uniqueConstraints =
        @UniqueConstraint(name = "uk_code_registration_member_code", columnNames = {"registrant_id", "reward_code_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CodeRegistration extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "code_registration_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reward_code_id", nullable = false, updatable = false)
    private RewardCode rewardCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RewardCodeType codeType;

    @Column(name = "registrant_id", nullable = false, updatable = false)
    private Long registrantId;

    // 바이트픽 코드 등록이면 추천인과 혜택 설정이 모두 null이다.
    @Column(updatable = false)
    private Long inviterId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "referral_reward_setting_id", updatable = false)
    private ReferralRewardSetting rewardSetting;

    @Column(nullable = false, updatable = false)
    private LocalDateTime registeredAt;

    private CodeRegistration(RewardCode rewardCode, Long registrantId, ReferralRewardSetting rewardSetting,
                             LocalDateTime registeredAt) {
        if (registrantId == null || registrantId <= 0 || registeredAt == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_CODE_REGISTRATION);
        }
        this.rewardCode = rewardCode;
        this.codeType = rewardCode.getCodeType();
        this.registrantId = registrantId;
        this.inviterId = rewardCode.getOwnerId();
        this.rewardSetting = rewardSetting;
        this.registeredAt = registeredAt;
    }

    public static CodeRegistration referral(RewardCode code, Long registrantId, ReferralRewardSetting setting,
                                            LocalDateTime registeredAt) {
        if (code == null || code.getCodeType() != RewardCodeType.PERSONAL || setting == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_CODE_REGISTRATION);
        }
        if (Objects.equals(code.getOwnerId(), registrantId)) {
            throw new InvalidRequestException(ErrorCode.SELF_REFERRAL_NOT_ALLOWED);
        }
        return new CodeRegistration(code, registrantId, setting, registeredAt);
    }

    public static CodeRegistration promotion(RewardCode code, Long registrantId, LocalDateTime registeredAt) {
        if (code == null || code.getCodeType() != RewardCodeType.PROMOTION) {
            throw new InvalidRequestException(ErrorCode.INVALID_CODE_REGISTRATION);
        }
        return new CodeRegistration(code, registrantId, null, registeredAt);
    }
}
