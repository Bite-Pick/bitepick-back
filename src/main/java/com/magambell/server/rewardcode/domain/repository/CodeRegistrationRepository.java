package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodeRegistrationRepository extends JpaRepository<CodeRegistration, Long> {
}
