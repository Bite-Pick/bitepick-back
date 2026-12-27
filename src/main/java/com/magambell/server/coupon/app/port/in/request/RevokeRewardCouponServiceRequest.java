package com.magambell.server.coupon.app.port.in.request;

public record RevokeRewardCouponServiceRequest(Long userId, Long memberCouponId) {
}
