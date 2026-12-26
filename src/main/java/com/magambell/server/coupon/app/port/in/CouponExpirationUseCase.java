package com.magambell.server.coupon.app.port.in;

public interface CouponExpirationUseCase {

    int expireBatch(int batchSize);
}
