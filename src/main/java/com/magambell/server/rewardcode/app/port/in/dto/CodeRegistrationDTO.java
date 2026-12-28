package com.magambell.server.rewardcode.app.port.in.dto;

import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import java.time.LocalDateTime;

public record CodeRegistrationDTO(Long registrationId, String code, LocalDateTime registeredAt,
                                  boolean newlyRegistered, MemberCouponDTO coupon) {

    public static CodeRegistrationDTO of(CodeRegistration registration, String code, boolean newlyRegistered,
                                         MemberCouponDTO coupon) {
        return new CodeRegistrationDTO(registration.getId(), code, registration.getRegisteredAt(), newlyRegistered, coupon);
    }
}
