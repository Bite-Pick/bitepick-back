package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.AvailableCouponPageDTO;
import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;
import com.magambell.server.coupon.app.port.in.request.AvailableCouponListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;

public interface CouponOrderQueryUseCase {

    AvailableCouponPageDTO getAvailableCoupons(AvailableCouponListServiceRequest request, Long userId);

    CouponQuoteDTO getQuote(CouponQuoteServiceRequest request, Long userId);
}
