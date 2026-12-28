package com.magambell.server.rewardcode.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.rewardcode.domain.enums.RewardCodeType;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/**
 * 추천인과 친구의 관계. 친구는 평생 한 번만 추천받으며, 방향과 관계없이 두 회원 사이에 관계를 하나만 둔다.
 * 회원 번호를 크기순으로 저장한 UNIQUE가 동시에 들어온 상호 추천도 막는다.
 */
@Getter
@Entity
@Immutable
@Table(name = "referral", uniqueConstraints = {
        @UniqueConstraint(name = "uk_referral_registration", columnNames = "code_registration_id"),
        @UniqueConstraint(name = "uk_referral_invitee", columnNames = "invitee_id"),
        @UniqueConstraint(name = "uk_referral_member_pair", columnNames = {"member_low_id", "member_high_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Referral extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "referral_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "code_registration_id", nullable = false, updatable = false)
    private CodeRegistration registration;

    @Column(nullable = false, updatable = false)
    private Long inviterId;

    @Column(name = "invitee_id", nullable = false, updatable = false)
    private Long inviteeId;

    @Column(name = "member_low_id", nullable = false, updatable = false)
    private Long memberLowId;

    @Column(name = "member_high_id", nullable = false, updatable = false)
    private Long memberHighId;

    private Referral(CodeRegistration registration) {
        this.registration = registration;
        this.inviterId = registration.getInviterId();
        this.inviteeId = registration.getRegistrantId();
        this.memberLowId = Math.min(inviterId, inviteeId);
        this.memberHighId = Math.max(inviterId, inviteeId);
    }

    public static Referral of(CodeRegistration registration) {
        if (registration == null || registration.getCodeType() != RewardCodeType.PERSONAL) {
            throw new InvalidRequestException(ErrorCode.INVALID_CODE_REGISTRATION);
        }
        return new Referral(registration);
    }
}
