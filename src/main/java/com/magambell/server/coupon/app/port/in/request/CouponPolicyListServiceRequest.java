package com.magambell.server.coupon.app.port.in.request;

import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;

/** page와 size를 제외한 조건은 null이면 적용하지 않는다. */
public record CouponPolicyListServiceRequest(int page, int size, String keyword, Boolean issuanceEnabled,
                                             CouponIssuanceMode issuanceMode, CouponDiscountType discountType,
                                             CouponCostBearer costBearer) {
}
