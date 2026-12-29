package com.magambell.server.coupon.domain.repository;

import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponPolicyVersionRepository extends JpaRepository<CouponPolicyVersion, Long>,
        CouponPolicyVersionRepositoryCustom {

    Optional<CouponPolicyVersion> findByPolicyIdAndVersionNumber(Long policyId, int versionNumber);

    // 불변 엔티티에는 Hibernate LockMode를 설정하지 않는다. SQL 잠금으로 현재 읽기만 보장한다.
    @Query(value = "select v.* from coupon_policy_version v "
            + "where v.coupon_policy_id = :policyId and v.version_number = :versionNumber for update",
            nativeQuery = true)
    Optional<CouponPolicyVersion> findVersionForIssuance(@Param("policyId") Long policyId,
                                                       @Param("versionNumber") int versionNumber);
}
