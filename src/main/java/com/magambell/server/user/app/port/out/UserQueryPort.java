package com.magambell.server.user.app.port.out;

import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.user.app.port.out.dto.MyPageStatsDTO;
import com.magambell.server.user.app.port.out.dto.UserInfoDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.util.List;
import java.util.Optional;

public interface UserQueryPort {

    boolean existsByEmail(String email);

    User getUser(String email, String password);

    Optional<User> findUserBySocial(ProviderType providerType, String providerId);

    UserInfoDTO getUserInfo(Long userId);

    User findById(Long userId);

    User findByIdForUpdate(Long userId);

    /** 사전 조회 없이 잠금 조회만 실행한다. 트랜잭션의 첫 조회로 호출하면 이후 조회가 잠금 이후의 데이터를 읽는다. */
    User findActiveByIdForUpdate(Long userId);

    boolean existsActiveCustomer(Long userId);

    /** 탈퇴 여부와 관계없이 같은 이메일로 가입한 다른 고객 회원이 있는지 확인한다. */
    boolean existsOtherCustomerByEmail(String email, Long userId);

    boolean existsUserBySocial(ProviderType providerType, String providerId);

    boolean existsByNickName(String nickName);

    MyPageStatsDTO getMyPageData(User user);

    List<Long> findActiveUserIdsByRole(UserRole userRole);
}
