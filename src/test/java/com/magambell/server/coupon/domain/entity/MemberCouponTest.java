package com.magambell.server.coupon.domain.entity;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MemberCouponTest {

    @Test
    @DisplayName("보유 쿠폰은 발급 당시 버전과 최초 발급 이력을 보존한다")
    void preservesIssuedBenefitsAndHistory() {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicyVersion first = policy.createVersion(terms().build());
        MemberCoupon coupon = create(customer("customer"), first, "event-1", EXPIRES_AT);
        policy.createVersion(terms().discountValue(500).build());
        policy.stopIssuance();

        assertThat(coupon.getPolicyVersion()).isSameAs(first);
        assertThat(coupon.getPolicyVersion().getTerms().getDiscountValue()).isEqualTo(1000);
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(coupon.getHistories()).singleElement().satisfies(history -> {
            assertThat(history.getHistoryType()).isEqualTo(CouponHistoryType.ISSUED);
            assertThat(history.getPreviousStatus()).isNull();
            assertThat(history.getNextStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
            assertThat(history.getOccurredAt()).isEqualTo(ISSUED_AT);
            assertThat(history.getMemberCoupon()).isSameAs(coupon);
        });
        assertThatThrownBy(() -> coupon.getHistories().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("미사용 쿠폰은 즉시 회수하고 한 번만 이력을 남긴다")
    void revokesAvailableCoupon() {
        MemberCoupon coupon = availableCoupon();

        assertThat(coupon.revoke(ISSUED_AT)).isTrue();
        assertThat(coupon.revoke(ISSUED_AT)).isFalse();

        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.REVOKED);
        assertThat(coupon.expireIfNecessary(EXPIRES_AT)).isFalse();
        assertThat(coupon.getHistories()).extracting(CouponHistory::getHistoryType)
                .containsExactly(CouponHistoryType.ISSUED, CouponHistoryType.REVOKED);
        assertThatThrownBy(() -> coupon.reserveForOrder(1L, 10000, ISSUED_AT)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("예약한 쿠폰은 회수를 결정해도 결제할 수 있고, 주문이 취소되면 돌려주지 않고 회수한다")
    void revokesUsedCouponAfterOrderCancellation() {
        MemberCoupon coupon = availableCoupon();
        coupon.reserveForOrder(1L, 10000, ISSUED_AT);

        assertThat(coupon.revoke(ISSUED_AT)).isTrue();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(coupon.confirmPayment(1L, ISSUED_AT)).isTrue();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.USED);

        assertThat(coupon.restoreAfterCancellation(1L, ISSUED_AT)).isTrue();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.REVOKED);
        assertThat(coupon.getReservedOrderId()).isNull();
        assertThat(coupon.getHistories().getLast().getNextStatus()).isEqualTo(MemberCouponStatus.REVOKED);
    }

    @Test
    @DisplayName("결제에 실패한 주문의 쿠폰도 회수가 결정됐으면 다시 사용할 수 없다")
    void revokesReservedCouponAfterPaymentFailure() {
        MemberCoupon coupon = availableCoupon();
        coupon.reserveForOrder(1L, 10000, ISSUED_AT);
        coupon.revoke(ISSUED_AT);

        assertThat(coupon.releaseFailedPayment(1L, ISSUED_AT)).isTrue();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.REVOKED);
    }

    @Test
    @DisplayName("이미 만료 처리된 쿠폰은 회수하지 않는다")
    void keepsExpiredCoupon() {
        MemberCoupon coupon = availableCoupon();
        coupon.expireIfNecessary(EXPIRES_AT);
        assertThat(coupon.revoke(EXPIRES_AT)).isFalse();
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.EXPIRED);
    }

    private MemberCoupon availableCoupon() {
        return create(customer("customer"),
                CouponPolicy.create(CouponIssuanceMode.REPEATABLE).createVersion(terms().build()), "reward", EXPIRES_AT);
    }

    @Test
    @DisplayName("한국 만료일의 마지막 순간까지 유효하고 다음 날 자정부터 만료된다")
    void usesExclusiveKoreanMidnightBoundary() {
        var version = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER).createVersion(terms().build());
        MemberCoupon coupon = create(customer("customer"), version, "event", EXPIRES_AT);

        assertThat(coupon.isExpiredAt(EXPIRES_AT.minusNanos(1))).isFalse();
        assertThat(coupon.isExpiredAt(EXPIRES_AT)).isTrue();
        assertThat(coupon.isExpiredAt(EXPIRES_AT.plusDays(1))).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("사장님과 관리자에게는 쿠폰을 발급하지 않는다")
    void rejectsNonCustomer(UserRole role) {
        var version = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER).createVersion(terms().build());
        assertThatThrownBy(() -> create(user("not-customer", role), version, "event", EXPIRES_AT))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_CUSTOMER_ONLY");
    }

    @Test
    @DisplayName("탈퇴 회원 및 잘못된 발급 정보는 거부한다")
    void rejectsInvalidIssue() {
        var version = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER).createVersion(terms().build());
        User withdrawn = customer("withdrawn");
        withdrawn.withdraw();
        assertThatThrownBy(() -> create(withdrawn, version, "event", EXPIRES_AT))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> create(customer("customer"), version, " ", EXPIRES_AT))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> create(customer("customer"), version, "event", EXPIRES_AT.minusMinutes(1)))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> create(customer("customer"), version, "event", EXPIRES_AT.minusDays(4)))
                .isInstanceOf(InvalidRequestException.class);
    }

    private MemberCoupon create(User user, CouponPolicyVersion version, String request, LocalDateTime expiry) {
        return MemberCoupon.create(user, version, CouponIssueSource.MANUAL, request, ISSUED_AT, expiry);
    }
}
