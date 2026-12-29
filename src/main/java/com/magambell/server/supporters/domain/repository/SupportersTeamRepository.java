package com.magambell.server.supporters.domain.repository;

import com.magambell.server.supporters.domain.entity.SupportersTeam;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface SupportersTeamRepository extends JpaRepository<SupportersTeam, Long>, SupportersTeamRepositoryCustom {

    Optional<SupportersTeam> findByIdAndEndedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SupportersTeam> findWithLockByIdAndEndedAtIsNull(Long id);
}
