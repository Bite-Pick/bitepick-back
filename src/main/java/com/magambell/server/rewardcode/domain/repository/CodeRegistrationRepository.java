package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CodeRegistrationRepository extends JpaRepository<CodeRegistration, Long>,
        CodeRegistrationRepositoryCustom {

    Optional<CodeRegistration> findByRegistrantIdAndRewardCodeId(Long registrantId, Long rewardCodeId);

    // 불변 엔티티에는 Hibernate LockMode를 설정하지 않는다. SQL 잠금으로 트랜잭션 시작 이후 커밋된 이력도 읽는다.
    @Query(value = "select r.* from code_registration r "
            + "where r.registrant_id = :registrantId and r.reward_code_id = :rewardCodeId for update", nativeQuery = true)
    Optional<CodeRegistration> findCommitted(@Param("registrantId") Long registrantId,
                                             @Param("rewardCodeId") Long rewardCodeId);
}
