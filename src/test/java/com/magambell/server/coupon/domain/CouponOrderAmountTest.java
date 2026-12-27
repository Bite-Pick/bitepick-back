package com.magambell.server.coupon.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.value.CouponOrderAmount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CouponOrderAmountTest {

    @Test
    @DisplayName("상품 판매가와 수량으로 쿠폰 적용 전 주문액을 계산한다")
    void multipliesSalePriceAndQuantity() {
        assertThat(CouponOrderAmount.from(5555, 2).value()).isEqualTo(11110);
        assertThat(CouponOrderAmount.from(0, 1).value()).isZero();
        assertThat(CouponOrderAmount.from(Integer.MAX_VALUE, 1).value()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("잘못된 가격·수량과 금액 오버플로를 거부한다")
    void rejectsInvalidOrOverflowingAmounts() {
        assertThatThrownBy(() -> CouponOrderAmount.from(null, 1)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> CouponOrderAmount.from(-1, 1)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> CouponOrderAmount.from(1000, 0)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> CouponOrderAmount.from(Integer.MAX_VALUE, 2)).isInstanceOf(InvalidRequestException.class);
    }
}
