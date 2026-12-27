package com.magambell.server.coupon.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "member_coupon", uniqueConstraints = {
        @UniqueConstraint(name = "uk_member_coupon_issue_request",
                columnNames = {"user_id", "issue_source", "issue_request_key"}),
        @UniqueConstraint(name = "uk_member_coupon_policy_slot",
                columnNames = {"user_id", "coupon_policy_id", "issuance_slot"}),
        @UniqueConstraint(name = "uk_member_coupon_reserved_order", columnNames = "reserved_order_id")
}, indexes = {
        @Index(name = "idx_member_coupon_user_status_expiry", columnList = "user_id,status,expires_at"),
        @Index(name = "idx_member_coupon_status_expiry", columnList = "status,expires_at")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberCoupon extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "member_coupon_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_policy_id", nullable = false, updatable = false)
    private CouponPolicy policy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_policy_version_id", nullable = false, updatable = false)
    private CouponPolicyVersion policyVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberCouponStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CouponIssueSource issueSource;

    @Column(nullable = false, length = 128, updatable = false)
    private String issueRequestKey;

    // 일반 정책은 SINGLE 슬롯을 공유하고, 반복 발급 정책은 지급 요청별 슬롯을 사용한다.
    @Column(nullable = false, length = 160, updatable = false)
    private String issuanceSlot;

    @Column(nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    // UTC로 저장한 한국 만료일 다음 날 00:00. 이 시각부터 사용 불가(exclusive).
    @Column(nullable = false, updatable = false)
    private LocalDateTime expiresAt;

    private Long reservedOrderId;

    // 회수를 결정한 시각. 주문에 사용 중인 쿠폰은 이 값만 기록하고 주문이 취소될 때 REVOKED로 바꾼다.
    private LocalDateTime revocationRequestedAt;

    @Version
    @Column(nullable = false)
    private long lockVersion;

    @OneToMany(mappedBy = "memberCoupon", cascade = CascadeType.PERSIST)
    private List<CouponHistory> histories = new ArrayList<>();

    private MemberCoupon(User user, CouponPolicyVersion policyVersion, CouponIssueSource issueSource,
                         String issueRequestKey, LocalDateTime issuedAt, LocalDateTime expiresAt) {
        if (user == null || user.getUserRole() != UserRole.CUSTOMER || user.getUserStatus() != UserStatus.ACTIVE) {
            throw new InvalidRequestException(ErrorCode.COUPON_CUSTOMER_ONLY);
        }
        if (policyVersion == null || issueSource == null || issueRequestKey == null
                || issueRequestKey.isBlank() || issueRequestKey.length() > 128
                || issuedAt == null || expiresAt == null || !issuedAt.isBefore(expiresAt)
                || !expiresAt.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Seoul"))
                .toLocalTime().equals(LocalTime.MIDNIGHT)) {
            throw new InvalidRequestException(ErrorCode.INVALID_MEMBER_COUPON);
        }
        this.user = user;
        this.policyVersion = policyVersion;
        this.policy = policyVersion.getPolicy();
        this.issueSource = issueSource;
        this.issueRequestKey = issueRequestKey;
        this.issuanceSlot = policy.getIssuanceMode() == CouponIssuanceMode.SINGLE_PER_MEMBER
                ? "SINGLE" : issueSource.name() + ":" + issueRequestKey;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
        this.status = MemberCouponStatus.AVAILABLE;
        this.histories.add(CouponHistory.issued(this, issuedAt));
    }

    /** 기간 계산·발급 가능 정책 선택·중복 요청 조회는 후속 발급 서비스에서 처리한다. */
    public static MemberCoupon create(User user, CouponPolicyVersion policyVersion, CouponIssueSource issueSource,
                                      String issueRequestKey, LocalDateTime issuedAt, LocalDateTime expiresAt) {
        return new MemberCoupon(user, policyVersion, issueSource, issueRequestKey, issuedAt, expiresAt);
    }

    public List<CouponHistory> getHistories() {
        return List.copyOf(histories);
    }

    public boolean isExpiredAt(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    public MemberCouponStatus effectiveStatusAt(LocalDateTime now) {
        return status == MemberCouponStatus.AVAILABLE && isExpiredAt(now) ? MemberCouponStatus.EXPIRED : status;
    }

    /** 예약·사용 중인 쿠폰은 만료 배치에서 변경하지 않는다. 예약 해제/복구 시 별도 판단한다. */
    public boolean expireIfNecessary(LocalDateTime now) {
        if (status != MemberCouponStatus.AVAILABLE || !isExpiredAt(now)) {
            return false;
        }
        status = MemberCouponStatus.EXPIRED;
        histories.add(CouponHistory.expired(this, now));
        return true;
    }

    public CouponDiscountResult quoteForOrder(int orderAmount, LocalDateTime now) {
        if (status != MemberCouponStatus.AVAILABLE || isExpiredAt(now)) {
            throw new InvalidRequestException(ErrorCode.COUPON_NOT_AVAILABLE);
        }
        return policyVersion.getTerms().calculateDiscount(orderAmount);
    }

    public CouponDiscountResult reserveForOrder(Long orderId, int orderAmount, LocalDateTime now) {
        if (orderId == null || orderId <= 0 || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        if (reservedOrderId != null) {
            throw new InvalidRequestException(ErrorCode.COUPON_NOT_AVAILABLE);
        }
        CouponDiscountResult amounts = quoteForOrder(orderAmount, now);
        status = MemberCouponStatus.RESERVED;
        reservedOrderId = orderId;
        histories.add(CouponHistory.reserved(this, orderId, now));
        return amounts;
    }

    public boolean confirmPayment(Long orderId, LocalDateTime now) {
        if (orderId == null || now == null || !orderId.equals(reservedOrderId)) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        if (status == MemberCouponStatus.USED) {
            return false;
        }
        if (status != MemberCouponStatus.RESERVED) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        status = MemberCouponStatus.USED;
        histories.add(CouponHistory.paymentChanged(this, orderId, CouponHistoryType.USED,
                MemberCouponStatus.USED, now));
        return true;
    }

    public boolean releaseFailedPayment(Long orderId, LocalDateTime now) {
        if (orderId == null || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        if (status != MemberCouponStatus.RESERVED || !orderId.equals(reservedOrderId)) {
            return false;
        }
        status = statusAfterReturn(now);
        reservedOrderId = null;
        histories.add(CouponHistory.paymentChanged(this, orderId, CouponHistoryType.RESERVATION_RELEASED, status, now));
        return true;
    }

    public boolean restoreAfterCancellation(Long orderId, LocalDateTime now) {
        if (orderId == null || now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        if (!orderId.equals(reservedOrderId)) {
            return false;
        }
        if (status == MemberCouponStatus.RESERVED) {
            return releaseFailedPayment(orderId, now);
        }
        if (status != MemberCouponStatus.USED) {
            return false;
        }
        status = statusAfterReturn(now);
        reservedOrderId = null;
        histories.add(CouponHistory.restored(this, orderId, status, now));
        return true;
    }

    /**
     * 지급 근거가 취소된 쿠폰을 회수한다. 주문에 예약·사용 중이면 그 주문의 할인은 유지하고,
     * 주문이 취소돼 쿠폰이 돌아올 때 회수한다. 이미 만료·회수됐으면 변경하지 않는다.
     */
    public boolean revoke(LocalDateTime now) {
        if (now == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_MEMBER_COUPON);
        }
        if (revocationRequestedAt != null || status == MemberCouponStatus.EXPIRED) {
            return false;
        }
        revocationRequestedAt = now;
        if (status == MemberCouponStatus.AVAILABLE) {
            status = MemberCouponStatus.REVOKED;
            histories.add(CouponHistory.revoked(this, now));
        }
        return true;
    }

    private MemberCouponStatus statusAfterReturn(LocalDateTime now) {
        if (revocationRequestedAt != null) {
            return MemberCouponStatus.REVOKED;
        }
        return isExpiredAt(now) ? MemberCouponStatus.EXPIRED : MemberCouponStatus.AVAILABLE;
    }
}
