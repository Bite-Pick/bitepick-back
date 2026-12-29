package com.magambell.server.supporters.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeQueryAdapter;
import com.magambell.server.rewardcode.app.service.PersonalRewardCodeIssuer;
import com.magambell.server.rewardcode.app.service.PersonalRewardCodeService;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamCommandAdapter;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamQueryAdapter;
import com.magambell.server.supporters.app.port.in.SupportersTeamUseCase;
import com.magambell.server.supporters.app.port.in.dto.SupportersTeamDTO;
import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamMemberDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersTeamSummaryDTO;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, SupportersTeamService.class, SupportersTeamEditor.class,
        SupportersTeamQueryAdapter.class, SupportersTeamCommandAdapter.class, PersonalRewardCodeService.class,
        PersonalRewardCodeIssuer.class, RewardCodeQueryAdapter.class, RewardCodeCommandAdapter.class,
        UserQueryAdapter.class})
class SupportersTeamServiceTest {

    @Autowired private SupportersTeamUseCase teamUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean(name = "couponClock") private Clock clock;

    private Long first;
    private Long second;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(ISSUED_AT.toInstant(ZoneOffset.UTC));
        first = saveUser("first", UserRole.CUSTOMER);
        second = saveUser("second", UserRole.CUSTOMER);
        tx(() -> entityManager.persist(RewardCode.personal(new RewardCodeText("AB2CD3EF"), first)));
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("SupportersMember", "SupportersTeam", "RewardCode", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("등록 시각에 활동을 시작하고, 기존 코드는 연결하며 코드가 없는 회원에게는 발급한다")
    void createsTeam() {
        SupportersTeamDTO team = teamUseCase.createTeam(" 아주대 A팀 ", Set.of(first, second));

        assertThat(team.name()).isEqualTo("아주대 A팀");
        assertThat(team.startedAt()).isEqualTo(ISSUED_AT);
        assertThat(team.members()).extracting(SupportersTeamMemberDTO::userId).containsExactly(first, second);
        assertThat(team.members().get(0).personalCode()).isEqualTo("AB2CD3EF");
        assertThat(team.members().get(1).personalCode()).hasSize(8);
        assertThat(teamUseCase.searchTeams("a팀", 1, 20).getContent())
                .containsExactly(new SupportersTeamSummaryDTO(team.teamId(), "아주대 A팀", ISSUED_AT, 2));
        assertThat(teamUseCase.searchTeams("B팀", 1, 20)).isEmpty();
    }

    @Test
    @DisplayName("고객이 아니거나 탈퇴한 회원, 이미 소속된 회원이 있으면 팀을 만들지 않는다")
    void rejectsInvalidMembers() {
        Long owner = saveUser("owner", UserRole.OWNER);
        Long withdrawn = saveUser("withdrawn", UserRole.CUSTOMER);
        withdraw(withdrawn);
        teamUseCase.createTeam("A팀", Set.of(first));

        assertRejected(() -> teamUseCase.createTeam("B팀", Set.of(second, owner)), ErrorCode.SUPPORTERS_CUSTOMER_ONLY);
        assertRejected(() -> teamUseCase.createTeam("B팀", Set.of(withdrawn)), ErrorCode.SUPPORTERS_CUSTOMER_ONLY);
        assertRejected(() -> teamUseCase.createTeam("B팀", Set.of(999L)), ErrorCode.SUPPORTERS_CUSTOMER_ONLY);
        assertRejected(() -> teamUseCase.createTeam("B팀", Set.of(second, first)), ErrorCode.SUPPORTERS_MEMBER_ALREADY_ASSIGNED);
        assertRejected(() -> teamUseCase.createTeam("B팀", Set.of()), ErrorCode.INVALID_SUPPORTERS_TEAM);
        assertThat(teamUseCase.searchTeams(null, 1, 20)).hasSize(1);
        assertThat(teamUseCase.createTeam("B팀", Set.of(second)).members()).hasSize(1);
    }

    @Test
    @DisplayName("이름 변경과 회원 추가·제외를 함께 처리하고 요청하지 않은 회원은 유지한다")
    void editsTeam() {
        Long third = saveUser("third", UserRole.CUSTOMER);
        Long teamId = teamUseCase.createTeam("A팀", Set.of(first, second)).teamId();

        SupportersTeamDTO edited = teamUseCase.editTeam(teamId,
                new EditSupportersTeamServiceRequest("B팀", Set.of(second, third), Set.of(first)));

        assertThat(edited.name()).isEqualTo("B팀");
        assertThat(edited.startedAt()).isEqualTo(ISSUED_AT);
        assertThat(edited.members()).extracting(SupportersTeamMemberDTO::userId).containsExactly(second, third);
        assertThat(edited.members()).extracting(SupportersTeamMemberDTO::personalCode).doesNotContainNull();
        assertThat(teamUseCase.createTeam("C팀", Set.of(first)).members().getFirst().personalCode()).isEqualTo("AB2CD3EF");
        assertThat(teamUseCase.editTeam(teamId, edit(null, Set.of(), Set.of(second, third))).members()).isEmpty();
        assertThat(teamUseCase.getTeam(teamId).name()).isEqualTo("B팀");
    }

    @Test
    @DisplayName("수정 중 일부라도 실패하면 이름과 제외를 포함해 모두 되돌린다")
    void rollsBackFailedEdit() {
        Long third = saveUser("third", UserRole.CUSTOMER);
        Long teamId = teamUseCase.createTeam("A팀", Set.of(first)).teamId();
        teamUseCase.createTeam("B팀", Set.of(second));

        assertRejected(() -> teamUseCase.editTeam(teamId, edit("C팀", Set.of(third, second), Set.of(first))),
                ErrorCode.SUPPORTERS_MEMBER_ALREADY_ASSIGNED);

        SupportersTeamDTO team = teamUseCase.getTeam(teamId);
        assertThat(team.name()).isEqualTo("A팀");
        assertThat(team.members()).extracting(SupportersTeamMemberDTO::userId).containsExactly(first);
        assertRejected(() -> edit(null, Set.of(first), Set.of(first)), ErrorCode.INVALID_SUPPORTERS_TEAM);
        assertRejected(() -> teamUseCase.editTeam(teamId, edit(" ", Set.of(), Set.of())), ErrorCode.INVALID_SUPPORTERS_TEAM);
    }

    @Test
    @DisplayName("팀을 삭제하면 종료 시각을 남기고 조회에서 빠지며, 회원은 추천코드를 유지한 채 다른 팀에 들어갈 수 있다")
    void endsTeam() {
        Long teamId = teamUseCase.createTeam("A팀", Set.of(first)).teamId();
        when(clock.instant()).thenReturn(ISSUED_AT.plusDays(30).toInstant(ZoneOffset.UTC));

        teamUseCase.endTeam(teamId);

        assertThat(entityManager.find(SupportersTeam.class, teamId).getEndedAt()).isEqualTo(ISSUED_AT.plusDays(30));
        assertThat(teamUseCase.searchTeams(null, 1, 20)).isEmpty();
        assertRejected(() -> teamUseCase.getTeam(teamId), ErrorCode.SUPPORTERS_TEAM_NOT_FOUND);
        assertRejected(() -> teamUseCase.endTeam(teamId), ErrorCode.SUPPORTERS_TEAM_NOT_FOUND);
        assertRejected(() -> teamUseCase.editTeam(teamId, edit("B팀", Set.of(), Set.of())), ErrorCode.SUPPORTERS_TEAM_NOT_FOUND);
        assertThat(teamUseCase.createTeam("B팀", Set.of(first)).members().getFirst().personalCode()).isEqualTo("AB2CD3EF");
    }

    @Test
    @DisplayName("소속 회원이 탈퇴하면 상태를 표시하고, 관리자가 제외할 수 있다")
    void showsWithdrawnMember() {
        Long teamId = teamUseCase.createTeam("A팀", Set.of(first, second)).teamId();
        withdraw(first);

        assertThat(teamUseCase.getTeam(teamId).members()).extracting(SupportersTeamMemberDTO::userStatus)
                .containsExactly(UserStatus.WITHDRAWN, UserStatus.ACTIVE);
        assertThat(teamUseCase.editTeam(teamId, edit(null, Set.of(), Set.of(first))).members()).hasSize(1);
    }

    @RepeatedTest(3)
    @DisplayName("같은 고객을 두 팀에 동시에 등록하면 한 팀만 만들어진다")
    void assignsOnceForConcurrentTeams() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Future<Boolean>> futures = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (String name : List.of("A팀", "B팀")) {
                futures.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        teamUseCase.createTeam(name, Set.of(first, second));
                        return true;
                    } catch (CustomException e) {
                        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SUPPORTERS_MEMBER_ALREADY_ASSIGNED.name());
                        return false;
                    }
                }));
            }
            assertThat(List.of(futures.get(0).get(10, TimeUnit.SECONDS), futures.get(1).get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(teamUseCase.searchTeams(null, 1, 20).getContent()).singleElement()
                .extracting(SupportersTeamSummaryDTO::memberCount).isEqualTo(2L);
    }

    private EditSupportersTeamServiceRequest edit(String name, Set<Long> add, Set<Long> remove) {
        return new EditSupportersTeamServiceRequest(name, add, remove);
    }

    private void withdraw(Long userId) {
        tx(() -> entityManager.find(User.class, userId).withdraw());
    }

    private Long saveUser(String name, UserRole role) {
        User user = user(name, role);
        tx(() -> entityManager.persist(user));
        return user.getId();
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class).extracting("errorCode").isEqualTo(expected.name());
    }
}
