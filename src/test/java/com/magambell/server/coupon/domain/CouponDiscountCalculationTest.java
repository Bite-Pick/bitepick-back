package com.magambell.server.coupon.domain;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CouponDiscountCalculationTest {

    @ParameterizedTest
    @CsvSource({"5000,1000,1000,4000", "5000,4999,4999,1"})
    @DisplayName("정액 할인 후 남은 금액을 계산한다")
    void calculatesFixedDiscount(int orderAmount, int value, int discount, int payment) {
        var result = terms().minimumOrderAmount(0).discountValue(value).build().calculateDiscount(orderAmount);
        assertThat(result.discountAmount()).isEqualTo(discount);
        assertThat(result.paymentAmount()).isEqualTo(payment);
    }

    @ParameterizedTest
    @CsvSource({"5555,15,2000,833", "11110,15,5000,1667", "20000,20,2000,2000",
            "5000,100,2000,2000", "2147483647,50,2147483647,1073741824"})
    @DisplayName("정률 할인은 원 단위 반올림·최대 할인액을 적용하고 오버플로 없이 계산한다")
    void calculatesPercentageDiscount(int orderAmount, int percent, int maximum, int expectedDiscount) {
        var result = terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(percent).maximumDiscountAmount(maximum).build().calculateDiscount(orderAmount);
        assertThat(result.discountAmount()).isEqualTo(expectedDiscount);
        assertThat(result.paymentAmount()).isEqualTo(orderAmount - expectedDiscount);
    }

    @ParameterizedTest
    @CsvSource({"101,70,71,30", "1,50,1,0", "2147483646,99,2126008810,21474836"})
    @DisplayName("매장 부담액은 원 미만 버림하고 잔여액은 플랫폼이 부담해 실제 할인액과 합계를 맞춘다")
    void preservesSharedCostSum(int discount, int platformPercent, int platformAmount, int storeAmount) {
        var result = terms().minimumOrderAmount(0).discountValue(discount).costBearer(CouponCostBearer.SHARED)
                .platformSharePercent(platformPercent).storeSharePercent(100 - platformPercent)
                .build().calculateDiscount(discount + 1);
        assertThat(result.platformDiscountAmount()).isEqualTo(platformAmount);
        assertThat(result.storeDiscountAmount()).isEqualTo(storeAmount);
        assertThat((long) result.platformDiscountAmount() + result.storeDiscountAmount()).isEqualTo(result.discountAmount());
    }

    @Test
    @DisplayName("전액 매장 부담 및 최대 할인액을 적용한 실제 할인액 기준 분담을 지원한다")
    void usesActualDiscountForCostBearing() {
        var storePaid = terms().minimumOrderAmount(0).costBearer(CouponCostBearer.STORE)
                .platformSharePercent(0).storeSharePercent(100).build().calculateDiscount(5000);
        assertThat(storePaid.platformDiscountAmount()).isZero();
        assertThat(storePaid.storeDiscountAmount()).isEqualTo(1000);
        var capped = terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(50).maximumDiscountAmount(101).costBearer(CouponCostBearer.SHARED)
                .platformSharePercent(70).storeSharePercent(30).build().calculateDiscount(5000);
        assertThat(capped.platformDiscountAmount()).isEqualTo(71);
        assertThat(capped.storeDiscountAmount()).isEqualTo(30);
    }

    @Test
    @DisplayName("최소 주문 금액의 경계를 검증한다")
    void validatesMinimumAmount() {
        var policyTerms = terms().build();
        assertThat(policyTerms.isApplicableTo(4999)).isFalse();
        assertThat(policyTerms.isApplicableTo(5000)).isTrue();
        assertThatThrownBy(() -> policyTerms.calculateDiscount(4999))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_MINIMUM_ORDER_AMOUNT_NOT_MET");
    }

    @Test
    @DisplayName("할인액이 0원으로 계산되는 쿠폰은 해당 주문에 적용하지 않는다")
    void rejectsZeroDiscount() {
        var policyTerms = terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(1).maximumDiscountAmount(1000).build();
        assertThat(policyTerms.isApplicableTo(49)).isFalse();
        assertThat(policyTerms.isApplicableTo(50)).isTrue();
        assertThatThrownBy(() -> policyTerms.calculateDiscount(49))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
    }

    @ParameterizedTest
    @CsvSource({"5000,5000", "5000,10000"})
    @DisplayName("주문액 이상의 정액 할인은 적용 불가로 처리한다")
    void rejectsFullOrExcessiveDiscount(int orderAmount, int discount) {
        var policyTerms = terms().minimumOrderAmount(0).discountValue(discount).build();
        assertThat(policyTerms.isApplicableTo(orderAmount)).isFalse();
        assertThatThrownBy(() -> policyTerms.calculateDiscount(orderAmount))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
    }

    @Test
    @DisplayName("반올림 때문에 주문액과 같아지는 정률 할인도 적용하지 않는다")
    void rejectsRoundedFullDiscount() {
        var policyTerms = terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(99).maximumDiscountAmount(1000).build();
        assertThat(policyTerms.isApplicableTo(49)).isFalse();
        assertThatThrownBy(() -> policyTerms.calculateDiscount(49)).isInstanceOf(InvalidRequestException.class);
    }
}
