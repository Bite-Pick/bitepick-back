package com.magambell.server.rewardcode.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.domain.enums.RewardCancelReason;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 등록 건의 단계·대상별 지급 이력. 적용할 쿠폰 정책 버전을 등록 시점에 확정하고, 근거 주문과 발급 쿠폰을 연결한다. */
@Getter
@Entity
@Table(name = "reward_grant", uniqueConstraints = {
        @UniqueConstraint(name = "uk_reward_grant_stage_role",
                columnNames = {"code_registration_id", "stage", "recipient_role"}),
        @UniqueConstraint(name = "uk_reward_grant_member_coupon", columnNames = "member_coupon_id")
}, indexes = {
        @Index(name = "idx_reward_grant_status_stage", columnList = "status,stage,code_registration_id"),
        @Index(name = "idx_reward_grant_source_order", columnList = "source_order_id")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardGrant extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "reward_grant_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "code_registration_id", nullable = false, updatable = false)
    private CodeRegistration registration;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RewardStage stage;

    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_role", nullable = false, length = 20, updatable = false)
    private RewardRecipientRole recipientRole;

    @Column(nullable = false, updatable = false)
    private Long recipientId;

    @Column(nullable = false, updatable = false)
    private Long couponPolicyId;

    @Column(nullable = false, updatable = false)
    private int couponPolicyVersionNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RewardGrantStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private RewardCancelReason cancelReason;

    @Column(name = "member_coupon_id")
    private Long memberCouponId;

    // 2차 보상의 근거가 된 첫 완료 주문. 1차 보상은 null이다.
    @Column(name = "source_order_id")
    private Long sourceOrderId;

    // 지급하거나 지급 없이 종료한 시각. 지급 대기 중이면 null이다.
    private LocalDateTime processedAt;

    private LocalDateTime revokedAt;

    @Version
    @Column(nullable = false)
    private long lockVersion;

    private RewardGrant(CodeRegistration registration, RewardStage stage, RewardRecipientRole recipientRole,
                        Long couponPolicyId, int couponPolicyVersionNumber) {
        if (registration == null || stage == null || recipientRole == null || couponPolicyId == null
                || couponPolicyVersionNumber <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
        this.registration = registration;
        this.stage = stage;
        this.recipientRole = recipientRole;
        this.recipientId = recipientRole == RewardRecipientRole.INVITER
                ? registration.getInviterId() : registration.getRegistrantId();
        if (recipientId == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
        this.couponPolicyId = couponPolicyId;
        this.couponPolicyVersionNumber = couponPolicyVersionNumber;
        this.status = RewardGrantStatus.PENDING;
    }

    /** 등록과 같은 트랜잭션에서 이미 발급한 쿠폰을 기록한다. */
    public static RewardGrant issuedAtRegistration(CodeRegistration registration, RewardRecipientRole role,
                                                    Long couponPolicyId, int couponPolicyVersionNumber,
                                                    Long memberCouponId, LocalDateTime now) {
        RewardGrant grant = new RewardGrant(registration, RewardStage.REGISTRATION, role,
                couponPolicyId, couponPolicyVersionNumber);
        grant.markIssued(memberCouponId, now);
        return grant;
    }

    public static RewardGrant awaitingFirstOrder(CodeRegistration registration, RewardRecipientRole role,
                                                  Long couponPolicyId, int couponPolicyVersionNumber) {
        return new RewardGrant(registration, RewardStage.FIRST_ORDER, role, couponPolicyId, couponPolicyVersionNumber);
    }

    public void issueForFirstOrder(Long memberCouponId, Long orderId, LocalDateTime now) {
        validateAwaitingFirstOrder(orderId);
        markIssued(memberCouponId, now);
        sourceOrderId = orderId;
    }

    public void cancelForFirstOrder(RewardCancelReason reason, Long orderId, LocalDateTime now) {
        validateAwaitingFirstOrder(orderId);
        if (reason == null || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
        status = RewardGrantStatus.CANCELED;
        cancelReason = reason;
        sourceOrderId = orderId;
        processedAt = now;
    }

    /** 이미 회수했거나 지급하지 않은 이력이면 false를 반환한다. */
    public boolean revoke(LocalDateTime now) {
        if (stage != RewardStage.FIRST_ORDER || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
        if (status != RewardGrantStatus.ISSUED) {
            return false;
        }
        status = RewardGrantStatus.REVOKED;
        revokedAt = now;
        return true;
    }

    private void markIssued(Long memberCouponId, LocalDateTime now) {
        if (memberCouponId == null || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
        this.memberCouponId = memberCouponId;
        this.status = RewardGrantStatus.ISSUED;
        this.processedAt = now;
    }

    private void validateAwaitingFirstOrder(Long orderId) {
        if (stage != RewardStage.FIRST_ORDER || status != RewardGrantStatus.PENDING || orderId == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_GRANT);
        }
    }
}
