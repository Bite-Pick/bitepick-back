package com.magambell.server.rewardcode.domain.repository;

import com.magambell.server.rewardcode.domain.entity.Referral;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferralRepository extends JpaRepository<Referral, Long> {

    boolean existsByInviteeId(Long inviteeId);

    boolean existsByMemberLowIdAndMemberHighId(Long memberLowId, Long memberHighId);
}
