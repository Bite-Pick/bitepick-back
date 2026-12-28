package com.magambell.server.rewardcode.app.service;

import com.magambell.server.rewardcode.app.port.out.RewardCodeCommandPort;
import com.magambell.server.rewardcode.app.port.out.RewardCodeQueryPort;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.user.app.port.out.UserQueryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 개인 추천코드를 한 회원에게 하나만 만든다. */
@Component
@RequiredArgsConstructor
@Transactional
public class PersonalRewardCodeIssuer {

    private final RewardCodeQueryPort rewardCodeQueryPort;
    private final RewardCodeCommandPort rewardCodeCommandPort;
    private final UserQueryPort userQueryPort;

    /**
     * 기존 회원의 최초 조회용. 새 트랜잭션의 첫 조회로 회원을 잠가야 같은 회원의 앞선 요청이 만든 코드를 볼 수 있다.
     * 따라서 이미 다른 데이터를 읽은 트랜잭션 안에서 호출하지 않는다.
     */
    public RewardCode issueIfAbsent(Long userId) {
        userQueryPort.findActiveByIdForUpdate(userId);
        return rewardCodeQueryPort.findPersonalCode(userId).orElseGet(() -> issue(userId));
    }

    /** 같은 트랜잭션에서 방금 가입한 회원용. 다른 요청이 볼 수 없는 회원이므로 기존 코드 확인과 잠금이 필요 없다. */
    public RewardCode issueForNewMember(Long userId) {
        return issue(userId);
    }

    private RewardCode issue(Long userId) {
        RewardCodeText code = RewardCodeText.randomPersonal();
        // 약 8,500억 개 중 하나이므로 충돌은 드물다. 조회와 저장 사이의 충돌은 UNIQUE가 막는다.
        while (rewardCodeQueryPort.exists(code)) {
            code = RewardCodeText.randomPersonal();
        }
        return rewardCodeCommandPort.save(RewardCode.personal(code, userId));
    }
}
