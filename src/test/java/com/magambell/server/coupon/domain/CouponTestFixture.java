package com.magambell.server.coupon.domain;

import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import com.magambell.server.user.app.port.in.dto.UserDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class CouponTestFixture {

    public static final LocalDateTime ISSUED_AT = LocalDateTime.of(2026, 1, 1, 3, 0);
    // 한국 시간 1월 4일 00:00부터 만료: 1월 3일 당일 끝까지 사용 가능.
    public static final LocalDateTime EXPIRES_AT = LocalDateTime.of(2026, 1, 3, 15, 0);

    private CouponTestFixture() {
    }

    public static CouponPolicyTerms.CouponPolicyTermsBuilder terms() {
        return CouponPolicyTerms.builder()
                .title("신규 고객 할인")
                .description("5,000원 이상 주문 시 1,000원 할인")
                .discountType(CouponDiscountType.FIXED_AMOUNT)
                .discountValue(1000)
                .minimumOrderAmount(5000)
                .validityType(CouponValidityType.FIXED_DATE)
                .fixedExpiryDate(LocalDate.of(2026, 1, 3))
                .issuanceStartsAt(ISSUED_AT.minusDays(1))
                .issuanceEndsAt(ISSUED_AT.plusDays(1))
                .costBearer(CouponCostBearer.PLATFORM)
                .platformSharePercent(100)
                .storeSharePercent(0);
    }

    public static User customer(String name) {
        return user(name, UserRole.CUSTOMER);
    }

    public static User user(String name, UserRole role) {
        return new UserDTO(name + "@example.com", "password", name, "01012345678", role).toUser();
    }
}
