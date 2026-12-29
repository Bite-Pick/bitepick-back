package com.magambell.server.supporters.domain.repository;

import com.magambell.server.supporters.domain.entity.SupportersMember;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportersMemberRepository extends JpaRepository<SupportersMember, Long>,
        SupportersMemberRepositoryCustom {

    @Query("select m.userId from SupportersMember m where m.team.id = :teamId")
    List<Long> findUserIdsByTeamId(@Param("teamId") Long teamId);

    @Modifying(flushAutomatically = true)
    @Query("delete from SupportersMember m where m.team.id = :teamId and m.userId in :userIds")
    void deleteByTeamIdAndUserIds(@Param("teamId") Long teamId, @Param("userIds") Collection<Long> userIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from SupportersMember m where m.team.id = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
