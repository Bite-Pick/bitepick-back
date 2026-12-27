package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardGrantRepository extends JpaRepository<RewardGrant, Long> {
}
