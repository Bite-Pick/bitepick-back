package com.magambell.server.rewardcode.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PersonalRewardCodeDTO;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.enums.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PersonalRewardCodeService implements PersonalRewardCodeUseCase {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final UserQueryPort userQueryPort;
    private final PersonalRewardCodeIssuer personalRewardCodeIssuer;

    // 대부분의 조회는 잠금 없이 끝내고, 코드가 없을 때만 별도 트랜잭션에서 회원을 잠그고 발급한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Override
    public PersonalRewardCodeDTO getMyCode(Long userId) {
        if (userQueryPort.findById(userId).getUserRole() != UserRole.CUSTOMER) {
            throw new UnauthorizedException(ErrorCode.REWARD_CODE_CUSTOMER_ONLY);
        }
        return PersonalRewardCodeDTO.from(rewardCodeQueryPort.findPersonalCode(userId)
                .orElseGet(() -> personalRewardCodeIssuer.issueIfAbsent(userId)));
    }
}
