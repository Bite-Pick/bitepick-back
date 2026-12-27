package com.magambell.server.coupon.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 버전이 바뀌어도 유지되는 정책 식별자와 신규 발급 스위치. */
@Getter
@Entity
@Table(name = "coupon_policy")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponPolicy extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "coupon_policy_id")
    private Long id;

    @Column(nullable = false)
    private boolean issuanceEnabled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private CouponIssuanceMode issuanceMode;

    @Column(nullable = false)
    private int latestVersionNumber;

    @Version
    @Column(nullable = false)
    private long lockVersion;

    private CouponPolicy(CouponIssuanceMode issuanceMode) {
        if (issuanceMode == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
        }
        this.issuanceMode = issuanceMode;
        this.issuanceEnabled = true;
    }

    public static CouponPolicy create(CouponIssuanceMode issuanceMode) {
        return new CouponPolicy(issuanceMode);
    }

    public CouponPolicyVersion createVersion(CouponPolicyTerms terms) {
        if (terms == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
        }
        CouponPolicyVersion next = new CouponPolicyVersion(this, latestVersionNumber + 1, terms);
        latestVersionNumber++;
        return next;
    }

    public void stopIssuance() {
        issuanceEnabled = false;
    }

    public void enableIssuance() {
        issuanceEnabled = true;
    }
}
