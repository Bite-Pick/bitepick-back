package com.magambell.server.coupon.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Getter
@Entity
@Immutable
@Table(name = "coupon_policy_version", uniqueConstraints =
        @UniqueConstraint(name = "uk_coupon_policy_version", columnNames = {"coupon_policy_id", "version_number"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponPolicyVersion extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "coupon_policy_version_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_policy_id", nullable = false, updatable = false)
    private CouponPolicy policy;

    @Column(nullable = false, updatable = false)
    private int versionNumber;

    @Embedded
    private CouponPolicyTerms terms;

    CouponPolicyVersion(CouponPolicy policy, int versionNumber, CouponPolicyTerms terms) {
        this.policy = policy;
        this.versionNumber = versionNumber;
        this.terms = terms;
    }
}
