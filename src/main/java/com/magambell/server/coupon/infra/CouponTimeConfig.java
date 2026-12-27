package com.magambell.server.coupon.infra;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CouponTimeConfig {

    @Bean("couponClock")
    public Clock couponClock() {
        return Clock.systemUTC();
    }
}
