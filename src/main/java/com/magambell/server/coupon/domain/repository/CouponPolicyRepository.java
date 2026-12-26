package com.magambell.server.coupon.domain.repository;

import com.magambell.server.coupon.domain.entity.CouponPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponPolicyRepository extends JpaRepository<CouponPolicy, Long> {

}
