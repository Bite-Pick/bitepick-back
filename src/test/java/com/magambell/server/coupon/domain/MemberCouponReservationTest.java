package com.magambell.server.coupon.domain;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberCouponReservationTest {

    @Test
    @DisplayName("예약은 주문 ID·상태·이력을 함께 변경하고 확정 할인액을 반환한다")
    void reservesOnce() {
        MemberCoupon coupon = coupon();
        var amounts = coupon.reserveForOrder(99L, 5000, ISSUED_AT);
        assertThat(amounts.discountAmount()).isEqualTo(1000);
        assertThat(amounts.paymentAmount()).isEqualTo(4000);
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(coupon.getReservedOrderId()).isEqualTo(99L);
        assertThat(coupon.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.RESERVED)
                .singleElement().satisfies(h -> assertThat(h.getOrderId()).isEqualTo(99L));
        assertThatThrownBy(() -> coupon.reserveForOrder(100L, 5000, ISSUED_AT))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_NOT_AVAILABLE");
        assertThat(coupon.getReservedOrderId()).isEqualTo(99L);
        assertThat(coupon.getHistories()).hasSize(2);
    }

    @Test
    @DisplayName("만료·최소 주문 미달·잘못된 주문 ID이면 상태와 이력을 변경하지 않는다")
    void rejectedReservationDoesNotMutateCoupon() {
        MemberCoupon coupon = coupon();
        assertThatThrownBy(() -> coupon.reserveForOrder(1L, 4999, ISSUED_AT)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> coupon.reserveForOrder(1L, 5000, EXPIRES_AT)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> coupon.reserveForOrder(null, 5000, ISSUED_AT)).isInstanceOf(InvalidRequestException.class);
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(coupon.getReservedOrderId()).isNull();
        assertThat(coupon.getHistories()).hasSize(1);
    }

    private MemberCoupon coupon() {
        var version = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER).createVersion(terms().build());
        return MemberCoupon.create(customer("customer"), version, CouponIssueSource.MANUAL, "request", ISSUED_AT, EXPIRES_AT);
    }
}
