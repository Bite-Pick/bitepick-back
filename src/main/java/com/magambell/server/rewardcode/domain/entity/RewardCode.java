package com.magambell.server.rewardcode.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 개인 추천코드와 바이트픽 발급 코드. 같은 입력값이 두 코드를 가리키지 않도록 한 테이블에서 유일성을 보장한다.
 * 할인 조건은 갖지 않으며, 개인 코드는 공통 혜택 설정을, 바이트픽 코드는 연결된 쿠폰 정책을 따른다.
 */
@Getter
@Entity
@Table(name = "reward_code", uniqueConstraints = {
        @UniqueConstraint(name = "uk_reward_code_code", columnNames = "code"),
        @UniqueConstraint(name = "uk_reward_code_owner", columnNames = "owner_id")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardCode extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "reward_code_id")
    private Long id;

    // 바이트픽 코드는 첫 등록 전까지만 바꿀 수 있다. 개인 코드는 바꾸지 않는다.
    @Column(nullable = false, length = 20)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RewardCodeType codeType;

    // 개인 코드의 소유 회원. 바이트픽 코드는 null이며, UNIQUE는 null을 중복으로 보지 않는다.
    @Column(name = "owner_id", updatable = false)
    private Long ownerId;

    // 바이트픽 코드가 지급할 쿠폰 정책. 첫 등록 전까지만 바꿀 수 있으며, 개인 코드는 null이다.
    private Long couponPolicyId;

    @Column(nullable = false)
    private boolean active;

    // 등록 가능 기간은 UTC 기준 [시작, 종료)이며, null이면 해당 방향으로 제한하지 않는다.
    private LocalDateTime registrationStartsAt;
    private LocalDateTime registrationEndsAt;

    // 이 코드로 지급할 수 있는 쿠폰의 총수량. null이면 제한하지 않는다.
    private Integer issuanceLimit;

    // 동시 요청에서도 한도를 지키도록 조건부 UPDATE로만 증가시킨다.
    @Column(nullable = false, updatable = false)
    private int issuedCount;

    private RewardCode(RewardCodeText code, RewardCodeType codeType, Long ownerId, Long couponPolicyId) {
        this.code = code.value();
        this.codeType = codeType;
        this.ownerId = ownerId;
        this.couponPolicyId = couponPolicyId;
        this.active = true;
    }

    public static RewardCode personal(RewardCodeText code, Long ownerId) {
        if (code == null || ownerId == null || ownerId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_CODE);
        }
        return new RewardCode(code, RewardCodeType.PERSONAL, ownerId, null);
    }

    public static RewardCode promotion(RewardCodeText code, Long couponPolicyId, LocalDateTime startsAt,
                                       LocalDateTime endsAt, Integer issuanceLimit) {
        validateSetting(code, couponPolicyId, startsAt, endsAt, issuanceLimit);
        RewardCode rewardCode = new RewardCode(code, RewardCodeType.PROMOTION, null, couponPolicyId);
        rewardCode.registrationStartsAt = startsAt;
        rewardCode.registrationEndsAt = endsAt;
        rewardCode.issuanceLimit = issuanceLimit;
        return rewardCode;
    }

    /** 발급 수량을 정확히 비교하도록 이 코드를 잠근 뒤 호출한다. */
    public void changeSetting(RewardCodeText code, Long couponPolicyId, LocalDateTime startsAt, LocalDateTime endsAt,
                              Integer issuanceLimit) {
        validateSetting(code, couponPolicyId, startsAt, endsAt, issuanceLimit);
        if (codeType != RewardCodeType.PROMOTION) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_CODE_SETTING);
        }
        if (issuedCount > 0 && !isSameReward(code.value(), couponPolicyId)) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_ALREADY_REGISTERED);
        }
        if (issuanceLimit != null && issuanceLimit < issuedCount) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_LIMIT_BELOW_ISSUED);
        }
        this.code = code.value();
        this.couponPolicyId = couponPolicyId;
        this.registrationStartsAt = startsAt;
        this.registrationEndsAt = endsAt;
        this.issuanceLimit = issuanceLimit;
    }

    private static void validateSetting(RewardCodeText code, Long couponPolicyId, LocalDateTime startsAt,
                                        LocalDateTime endsAt, Integer issuanceLimit) {
        if (code == null || couponPolicyId == null || couponPolicyId <= 0
                || (startsAt != null && endsAt != null && !startsAt.isBefore(endsAt))
                || (issuanceLimit != null && issuanceLimit <= 0)) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_CODE_SETTING);
        }
    }

    public boolean isSameReward(String code, Long couponPolicyId) {
        return this.code.equals(code) && Objects.equals(this.couponPolicyId, couponPolicyId);
    }

    public void deactivate() {
        active = false;
    }

    public void activate() {
        active = true;
    }

    /** 잠금 없이 소진 여부를 미리 확인한다. 실제 한도는 발급 수량의 조건부 갱신이 보장한다. */
    public boolean isIssuanceLimitReached() {
        return issuanceLimit != null && issuedCount >= issuanceLimit;
    }

    public void validateRegistrable(LocalDateTime now) {
        if (!active) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_INACTIVE);
        }
        if ((registrationStartsAt != null && now.isBefore(registrationStartsAt))
                || (registrationEndsAt != null && !now.isBefore(registrationEndsAt))) {
            throw new InvalidRequestException(ErrorCode.REWARD_CODE_OUTSIDE_PERIOD);
        }
    }
}
