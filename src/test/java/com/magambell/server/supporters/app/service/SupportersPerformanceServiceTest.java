package com.magambell.server.supporters.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCancelReason;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.supporters.adapter.out.persistence.SupportersPerformanceQueryAdapter;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamCommandAdapter;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamQueryAdapter;
import com.magambell.server.supporters.app.port.in.SupportersPerformanceUseCase;
import com.magambell.server.supporters.app.port.out.SupportersTeamCommandPort;
import com.magambell.server.supporters.app.port.out.response.RewardCountDTO;
import com.magambell.server.supporters.app.port.out.response.SupportersMemberSummaryDTO;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserStatus;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, SupportersPerformanceService.class,
        SupportersPerformanceQueryAdapter.class, SupportersTeamQueryAdapter.class, SupportersTeamCommandAdapter.class})
class SupportersPerformanceServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 3, 0);
    private static final RewardRecipientRole INVITER = RewardRecipientRole.INVITER;
    private static final RewardRecipientRole REGISTRANT = RewardRecipientRole.REGISTRANT;

    @Autowired private SupportersPerformanceUseCase performanceUseCase;
    @Autowired private SupportersTeamCommandPort teamCommandPort;
    @Autowired private EntityManager entityManager;

    private ReferralRewardSetting setting;
    private RewardCode kim;
    private RewardCode lee;
    private SupportersTeam team;
    private long nextId = 1000;

    @BeforeEach
    void setUp() {
        setting = ReferralRewardSetting.builder().versionNumber(1).enabled(true).registrationInviterPolicyId(10L).build();
        entityManager.persist(setting);
        kim = personal("kim", "AAAA2222");
        lee = personal("lee", "BBBB2222");
        team = saveTeam("A팀", kim.getOwnerId(), lee.getOwnerId());
    }

    @Test
    @DisplayName("추천인과 친구가 모두 받아도 추천 한 건은 단계마다 한 번만 센다")
    void countsReferralOncePerStage() {
        CodeRegistration both = referral(kim);
        issueFirst(both, INVITER);
        issueFirst(both, REGISTRANT);
        issueSecond(both, INVITER);
        issueSecond(both, REGISTRANT);
        issueFirst(referral(kim), REGISTRANT);

        assertThat(memberCounts(null)).isEqualTo(Map.of(kim.getOwnerId(), new RewardCountDTO(2, 1),
                lee.getOwnerId(), RewardCountDTO.NONE));
    }

    @Test
    @DisplayName("지급 대기와 미지급 종료는 제외하고, 지급 후 회수한 보상은 유지한다")
    void countsOnlyIssuedRewards() {
        CodeRegistration pending = referral(kim);
        entityManager.persist(RewardGrant.awaitingFirstOrder(pending, INVITER, 10L, 1));
        RewardGrant canceled = RewardGrant.awaitingFirstOrder(referral(kim), INVITER, 10L, 1);
        canceled.cancelForFirstOrder(RewardCancelReason.values()[0], nextId++, NOW);
        entityManager.persist(canceled);
        assertThat(memberCounts(null)).containsEntry(kim.getOwnerId(), RewardCountDTO.NONE);

        issueSecond(referral(kim), INVITER).revoke(NOW.plusDays(1));
        assertThat(memberCounts(null)).containsEntry(kim.getOwnerId(), new RewardCountDTO(0, 1));
    }

    @Test
    @DisplayName("팀 실적은 현재 회원의 합계이며, 바이트픽 코드 등록과 소속 없는 회원의 실적은 제외한다")
    void sumsCurrentMembers() {
        issueFirst(referral(kim), INVITER);
        issueFirst(referral(lee), INVITER);
        issueSecond(referral(lee), INVITER);
        issueFirst(referral(personal("outsider", "CCCC2222")), INVITER);
        RewardCode promotion = RewardCode.promotion(new RewardCodeText("WELCOME"), 10L, null, null, null);
        entityManager.persist(promotion);
        CodeRegistration registration = CodeRegistration.promotion(promotion, kim.getOwnerId(), NOW);
        entityManager.persist(registration);
        issueFirst(registration, REGISTRANT);
        SupportersTeam other = saveTeam("B팀");

        assertThat(teamCounts()).isEqualTo(Map.of("A팀", new RewardCountDTO(2, 1), "B팀", RewardCountDTO.NONE));

        // 소속을 옮기면 이전 실적도 새 팀의 합계로 옮겨간다.
        teamCommandPort.removeMembers(team, List.of(lee.getOwnerId()));
        teamCommandPort.addMembers(other, List.of(lee.getOwnerId()));
        assertThat(teamCounts()).isEqualTo(Map.of("A팀", new RewardCountDTO(1, 0), "B팀", new RewardCountDTO(1, 1)));
        assertThat(memberCounts(other.getId())).containsOnlyKeys(lee.getOwnerId());
    }

    @Test
    @DisplayName("회원 정보와 소속 팀을 함께 보여주고, 탈퇴한 회원도 소속된 동안 유지한다")
    void showsMembers() {
        entityManager.find(User.class, kim.getOwnerId()).withdraw();
        SupportersTeam other = saveTeam("B팀", personal("park", "DDDD2222").getOwnerId());

        var page = performanceUseCase.getMemberPerformances(null, 1, 2);
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(performance -> performance.member().teamId())
                .containsExactly(other.getId(), team.getId());
        SupportersMemberSummaryDTO member = page.getContent().get(1).member();
        assertThat(member.userId()).isEqualTo(kim.getOwnerId());
        assertThat(member.personalCode()).isEqualTo("AAAA2222");
        assertThat(member.teamName()).isEqualTo("A팀");
        assertThat(member.userStatus()).isEqualTo(UserStatus.WITHDRAWN);
        assertThat(performanceUseCase.getMemberPerformances(team.getId(), 2, 1).getContent()).singleElement()
                .extracting(performance -> performance.member().name()).isEqualTo("lee");
    }

    @Test
    @DisplayName("종료한 팀은 성과에서 제외하고, 종료한 팀을 지정한 조회는 거부한다")
    void excludesEndedTeam() {
        issueFirst(referral(kim), INVITER);
        teamCommandPort.removeAllMembers(team);
        team.end(NOW.plusDays(1));
        teamCommandPort.saveTeam(team);

        assertThat(performanceUseCase.getTeamPerformances(1, 20)).isEmpty();
        assertThat(performanceUseCase.getMemberPerformances(null, 1, 20)).isEmpty();
        assertThatThrownBy(() -> performanceUseCase.getMemberPerformances(team.getId(), 1, 20))
                .isInstanceOf(NotFoundException.class);
    }

    private Map<Long, RewardCountDTO> memberCounts(Long teamId) {
        entityManager.flush();
        return performanceUseCase.getMemberPerformances(teamId, 1, 20).stream()
                .collect(Collectors.toMap(performance -> performance.member().userId(),
                        performance -> performance.rewardCount()));
    }

    private Map<String, RewardCountDTO> teamCounts() {
        entityManager.flush();
        return performanceUseCase.getTeamPerformances(1, 20).stream()
                .collect(Collectors.toMap(performance -> performance.team().name(), performance -> performance.rewardCount()));
    }

    private SupportersTeam saveTeam(String name, Long... userIds) {
        SupportersTeam saved = teamCommandPort.saveTeam(SupportersTeam.start(name, NOW));
        teamCommandPort.addMembers(saved, List.of(userIds));
        return saved;
    }

    private RewardCode personal(String name, String code) {
        User user = customer(name);
        entityManager.persist(user);
        RewardCode rewardCode = RewardCode.personal(new RewardCodeText(code), user.getId());
        entityManager.persist(rewardCode);
        return rewardCode;
    }

    private CodeRegistration referral(RewardCode code) {
        CodeRegistration registration = CodeRegistration.referral(code, nextId++, setting, NOW);
        entityManager.persist(registration);
        return registration;
    }

    private void issueFirst(CodeRegistration registration, RewardRecipientRole role) {
        entityManager.persist(RewardGrant.issuedAtRegistration(registration, role, 10L, 1, nextId++, NOW));
    }

    private RewardGrant issueSecond(CodeRegistration registration, RewardRecipientRole role) {
        RewardGrant grant = RewardGrant.awaitingFirstOrder(registration, role, 10L, 1);
        grant.issueForFirstOrder(nextId++, nextId++, NOW);
        entityManager.persist(grant);
        return grant;
    }
}
