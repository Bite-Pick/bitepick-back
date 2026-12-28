package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeQueryAdapter;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.domain.repository.RewardCodeRepository;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.repository.UserRepository;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, PersonalRewardCodeService.class, PersonalRewardCodeIssuer.class,
        RewardCodeQueryAdapter.class, RewardCodeCommandAdapter.class, UserQueryAdapter.class})
class PersonalRewardCodeServiceTest {

    @Autowired private PersonalRewardCodeUseCase personalRewardCodeUseCase;
    @Autowired private RewardCodeRepository rewardCodeRepository;
    @Autowired private UserRepository userRepository;

    @AfterEach
    void cleanCommittedFixtures() {
        rewardCodeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("코드가 없는 기존 고객은 최초 조회 시 발급받고 이후 같은 코드를 조회한다")
    void issuesOnFirstLookup() {
        Long first = userRepository.save(customer("first")).getId();
        Long second = userRepository.save(customer("second")).getId();

        String code = personalRewardCodeUseCase.getMyCode(first).code();

        assertThat(personalRewardCodeUseCase.getMyCode(first).code()).isEqualTo(code);
        assertThat(personalRewardCodeUseCase.getMyCode(second).code()).isNotEqualTo(code);
        assertThat(rewardCodeRepository.count()).isEqualTo(2);
    }

    @RepeatedTest(3)
    @DisplayName("같은 고객의 최초 조회가 동시에 들어와도 코드는 하나만 발급한다")
    void issuesOnceForConcurrentLookups() throws Exception {
        Long userId = userRepository.save(customer("concurrent")).getId();
        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<String> lookup = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return personalRewardCodeUseCase.getMyCode(userId).code();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(lookup);
            var second = executor.submit(lookup);
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
        }
        assertThat(rewardCodeRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("고객이 아닌 계정에는 발급하지 않는다")
    void rejectsNonCustomer(UserRole role) {
        Long userId = userRepository.save(user("not-customer", role)).getId();

        assertThatThrownBy(() -> personalRewardCodeUseCase.getMyCode(userId)).isInstanceOf(UnauthorizedException.class);
        assertThat(rewardCodeRepository.count()).isZero();
    }

    @Test
    @DisplayName("탈퇴한 고객에게는 발급하지 않는다")
    void rejectsWithdrawnCustomer() {
        User withdrawn = customer("withdrawn");
        withdrawn.withdraw();
        Long userId = userRepository.save(withdrawn).getId();

        assertThatThrownBy(() -> personalRewardCodeUseCase.getMyCode(userId)).isInstanceOf(NotFoundException.class);
        assertThat(rewardCodeRepository.count()).isZero();
    }
}
