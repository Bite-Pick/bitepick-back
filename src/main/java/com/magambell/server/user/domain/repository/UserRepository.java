package com.magambell.server.user.domain.repository;

import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import com.magambell.server.user.domain.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface UserRepository extends JpaRepository<User, Long>, UserRepositoryCustom {

    boolean existsByEmailAndUserStatus(String email, UserStatus userStatus);

    Optional<User> findByEmailAndPasswordAndUserStatus(String email, String password, UserStatus userStatus);

    boolean existsByIdAndUserRoleAndUserStatus(Long userId, UserRole userRole, UserStatus userStatus);

    boolean existsByEmailAndUserRoleAndIdNot(String email, UserRole userRole, Long userId);

    boolean existsByNickNameAndUserStatus(String nickName, UserStatus userStatus);

    Optional<User> findByIdAndUserStatus(Long userId, UserStatus userStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findWithLockByIdAndUserStatus(Long userId, UserStatus userStatus);
}
