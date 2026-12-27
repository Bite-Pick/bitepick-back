package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.RewardCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RewardCodeRepository extends JpaRepository<RewardCode, Long> {

    Optional<RewardCode> findByOwnerId(Long ownerId);

    Optional<RewardCode> findByCode(String code);

    boolean existsByCode(String code);

    @Modifying(flushAutomatically = true)
    @Query("update RewardCode c set c.issuedCount = c.issuedCount + 1 "
            + "where c.id = :rewardCodeId and (c.issuanceLimit is null or c.issuedCount < c.issuanceLimit)")
    int increaseIssuedCountWithinLimit(@Param("rewardCodeId") Long rewardCodeId);
}
