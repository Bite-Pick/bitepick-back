package com.magambell.server.coupon.domain.entity;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CouponPolicyValidityTest {

    @Test
    @DisplayName("고정 만료일의 한국 자정을 UTC 미포함 상한으로 변환한다")
    void fixedExpiryUsesKoreanEndOfDay() {
        assertThat(terms().build().calculateExpiresAt(ISSUED_AT)).isEqualTo(EXPIRES_AT);
        assertThat(terms().build().calculateExpiresAt(EXPIRES_AT.minusNanos(1))).isEqualTo(EXPIRES_AT);
    }

    @Test
    @DisplayName("발급일 미포함 3일은 한국 1월 1일 발급 시 1월 4일 끝까지이다")
    void relativeExpiryExcludesIssueDate() {
        CouponPolicyTerms policyTerms = terms().validityType(CouponValidityType.DAYS_AFTER_ISSUE)
                .fixedExpiryDate(null).validityDays(3).build();

        assertThat(policyTerms.calculateExpiresAt(ISSUED_AT)).isEqualTo(EXPIRES_AT.plusDays(1));
        // UTC 1월 1일 15:00은 이미 한국 1월 2일이다.
        assertThat(policyTerms.calculateExpiresAt(LocalDateTime.of(2026, 1, 1, 15, 0)))
                .isEqualTo(EXPIRES_AT.plusDays(2));
    }

    @Test
    @DisplayName("상대 기한은 윤년과 연도 변경에도 한국 날짜 기준으로 계산한다")
    void relativeExpiryCrossesCalendarBoundaries() {
        CouponPolicyTerms policyTerms = terms().validityType(CouponValidityType.DAYS_AFTER_ISSUE)
                .fixedExpiryDate(null).validityDays(1).build();

        assertThat(policyTerms.calculateExpiresAt(LocalDateTime.of(2028, 2, 28, 3, 0)))
                .isEqualTo(LocalDateTime.of(2028, 2, 29, 15, 0));
        assertThat(policyTerms.calculateExpiresAt(LocalDateTime.of(2026, 12, 31, 3, 0)))
                .isEqualTo(LocalDateTime.of(2027, 1, 1, 15, 0));
    }

    @Test
    @DisplayName("이미 만료된 고정 기한 쿠폰을 발급하지 않는다")
    void rejectsExpiredPolicy() {
        assertThatThrownBy(() -> terms().build().calculateExpiresAt(EXPIRES_AT))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_ALREADY_EXPIRED");
    }

    @Test
    @DisplayName("발급 기간의 시작은 포함하고 종료는 제외한다")
    void usesHalfOpenIssuancePeriod() {
        CouponPolicyTerms policyTerms = terms().issuanceStartsAt(ISSUED_AT).issuanceEndsAt(ISSUED_AT.plusDays(1)).build();
        policyTerms.validateIssuanceTime(ISSUED_AT);
        policyTerms.validateIssuanceTime(ISSUED_AT.plusDays(1).minusNanos(1));
        assertThatThrownBy(() -> policyTerms.validateIssuanceTime(ISSUED_AT.minusNanos(1)))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_OUTSIDE_ISSUANCE_PERIOD");
        assertThatThrownBy(() -> policyTerms.validateIssuanceTime(ISSUED_AT.plusDays(1)))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_OUTSIDE_ISSUANCE_PERIOD");
    }

    @Test
    @DisplayName("발급 기간 경계가 없으면 제한하지 않고 잘못된 발급 시각은 거부한다")
    void allowsUnboundedIssuancePeriod() {
        CouponPolicyTerms policyTerms = terms().issuanceStartsAt(null).issuanceEndsAt(null).build();
        policyTerms.validateIssuanceTime(ISSUED_AT.minusYears(1));
        policyTerms.validateIssuanceTime(ISSUED_AT.plusYears(1));
        assertThatThrownBy(() -> policyTerms.validateIssuanceTime(null)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> policyTerms.calculateExpiresAt(null)).isInstanceOf(InvalidRequestException.class);
    }
}
