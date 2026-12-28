package com.magambell.server.coupon.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** 발급·예약·사용·복구의 추가 전용 이력. 과거 주문 연결은 예약 해제 후에도 보존한다. */
@Getter
@Entity
@Immutable
@Table(name = "coupon_history", indexes =
        @Index(name = "idx_coupon_history_coupon_time", columnList = "member_coupon_id,occurred_at"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponHistory extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "coupon_history_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_coupon_id", nullable = false, updatable = false)
    private MemberCoupon memberCoupon;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private CouponHistoryType historyType;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, updatable = false)
    private MemberCouponStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private MemberCouponStatus nextStatus;

    @Column(updatable = false)
    private Long orderId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    private CouponHistory(MemberCoupon memberCoupon, LocalDateTime occurredAt) {
        this.memberCoupon = memberCoupon;
        this.historyType = CouponHistoryType.ISSUED;
        this.nextStatus = MemberCouponStatus.AVAILABLE;
        this.occurredAt = occurredAt;
    }

    static CouponHistory issued(MemberCoupon memberCoupon, LocalDateTime occurredAt) {
        return new CouponHistory(memberCoupon, occurredAt);
    }

    static CouponHistory expired(MemberCoupon memberCoupon, LocalDateTime occurredAt) {
        CouponHistory history = new CouponHistory(memberCoupon, occurredAt);
        history.historyType = CouponHistoryType.EXPIRED;
        history.previousStatus = MemberCouponStatus.AVAILABLE;
        history.nextStatus = MemberCouponStatus.EXPIRED;
        return history;
    }

    static CouponHistory revoked(MemberCoupon memberCoupon, LocalDateTime occurredAt) {
        CouponHistory history = new CouponHistory(memberCoupon, occurredAt);
        history.historyType = CouponHistoryType.REVOKED;
        history.previousStatus = MemberCouponStatus.AVAILABLE;
        history.nextStatus = MemberCouponStatus.REVOKED;
        return history;
    }

    static CouponHistory reserved(MemberCoupon memberCoupon, Long orderId, LocalDateTime occurredAt) {
        CouponHistory history = new CouponHistory(memberCoupon, occurredAt);
        history.historyType = CouponHistoryType.RESERVED;
        history.previousStatus = MemberCouponStatus.AVAILABLE;
        history.nextStatus = MemberCouponStatus.RESERVED;
        history.orderId = orderId;
        return history;
    }

    static CouponHistory paymentChanged(MemberCoupon coupon, Long orderId, CouponHistoryType type,
                                         MemberCouponStatus nextStatus, LocalDateTime occurredAt) {
        CouponHistory history = new CouponHistory(coupon, occurredAt);
        history.historyType = type;
        history.previousStatus = MemberCouponStatus.RESERVED;
        history.nextStatus = nextStatus;
        history.orderId = orderId;
        return history;
    }

    static CouponHistory restored(MemberCoupon coupon, Long orderId, MemberCouponStatus nextStatus,
                                   LocalDateTime occurredAt) {
        CouponHistory history = new CouponHistory(coupon, occurredAt);
        history.historyType = CouponHistoryType.RESTORED;
        history.previousStatus = MemberCouponStatus.USED;
        history.nextStatus = nextStatus;
        history.orderId = orderId;
        return history;
    }
}
