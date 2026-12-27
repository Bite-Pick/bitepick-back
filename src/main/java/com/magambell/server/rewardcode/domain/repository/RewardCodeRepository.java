package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.RewardCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardCodeRepository extends JpaRepository<RewardCode, Long> {

    Optional<RewardCode> findByOwnerId(Long ownerId);

    boolean existsByCode(String code);
}
