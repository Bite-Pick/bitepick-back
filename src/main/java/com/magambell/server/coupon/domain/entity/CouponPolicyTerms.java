package com.magambell.server.coupon.domain.entity;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 발급 이후 변경하지 않는 정책 조건. 시각은 UTC, 만료 날짜는 한국 달력 기준이다. */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponPolicyTerms {

    @Column(nullable = false, length = 100, updatable = false)
    private String title;

    @Column(nullable = false, length = 1000, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CouponDiscountType discountType;

    @Column(nullable = false, updatable = false)
    private int discountValue;

    @Column(updatable = false)
    private Integer maximumDiscountAmount;

    @Column(nullable = false, updatable = false)
    private int minimumOrderAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CouponValidityType validityType;

    @Column(updatable = false)
    private LocalDate fixedExpiryDate;

    @Column(updatable = false)
    private Integer validityDays;

    @Column(updatable = false)
    private LocalDateTime issuanceStartsAt;

    @Column(updatable = false)
    private LocalDateTime issuanceEndsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CouponCostBearer costBearer;

    @Column(nullable = false, updatable = false)
    private int platformSharePercent;

    @Column(nullable = false, updatable = false)
    private int storeSharePercent;

    @Builder(toBuilder = true)
    private CouponPolicyTerms(String title, String description, CouponDiscountType discountType,
                              int discountValue, Integer maximumDiscountAmount, int minimumOrderAmount,
                              CouponValidityType validityType, LocalDate fixedExpiryDate, Integer validityDays,
                              LocalDateTime issuanceStartsAt, LocalDateTime issuanceEndsAt,
                              CouponCostBearer costBearer, int platformSharePercent, int storeSharePercent) {
        validateText(title, description);
        validateDiscount(discountType, discountValue, maximumDiscountAmount, minimumOrderAmount);
        validateValidity(validityType, fixedExpiryDate, validityDays);
        if (issuanceStartsAt != null && issuanceEndsAt != null
                && !issuanceStartsAt.isBefore(issuanceEndsAt)) {
            throw invalidPolicy();
        }
        validateCost(costBearer, platformSharePercent, storeSharePercent);
        this.title = title;
        this.description = description;
        this.discountType = discountType;
        this.discountValue = discountValue;
        this.maximumDiscountAmount = maximumDiscountAmount;
        this.minimumOrderAmount = minimumOrderAmount;
        this.validityType = validityType;
        this.fixedExpiryDate = fixedExpiryDate;
        this.validityDays = validityDays;
        this.issuanceStartsAt = issuanceStartsAt;
        this.issuanceEndsAt = issuanceEndsAt;
        this.costBearer = costBearer;
        this.platformSharePercent = platformSharePercent;
        this.storeSharePercent = storeSharePercent;
    }

    private static void validateText(String title, String description) {
        if (title == null || title.isBlank() || title.length() > 100
                || description == null || description.length() > 1000) {
            throw invalidPolicy();
        }
    }

    private static void validateDiscount(CouponDiscountType type, int value, Integer maximum, int minimum) {
        if (type == null || value <= 0 || minimum < 0) {
            throw invalidPolicy();
        }
        if (type == CouponDiscountType.FIXED_AMOUNT && maximum != null) {
            throw invalidPolicy();
        }
        if (type == CouponDiscountType.PERCENTAGE && (value > 100 || maximum == null || maximum <= 0)) {
            throw invalidPolicy();
        }
    }

    private static void validateValidity(CouponValidityType type, LocalDate date, Integer days) {
        if (type == null
                || (type == CouponValidityType.FIXED_DATE && (date == null || days != null))
                || (type == CouponValidityType.DAYS_AFTER_ISSUE && (date != null || days == null || days <= 0))) {
            throw invalidPolicy();
        }
    }

    private static void validateCost(CouponCostBearer bearer, int platform, int store) {
        if (bearer == null || platform < 0 || platform > 100 || store < 0 || store > 100
                || platform + store != 100
                || (bearer == CouponCostBearer.PLATFORM && platform != 100)
                || (bearer == CouponCostBearer.STORE && store != 100)
                || (bearer == CouponCostBearer.SHARED && (platform == 0 || store == 0))) {
            throw invalidPolicy();
        }
    }

    private static InvalidRequestException invalidPolicy() {
        return new InvalidRequestException(ErrorCode.INVALID_COUPON_POLICY);
    }
}
