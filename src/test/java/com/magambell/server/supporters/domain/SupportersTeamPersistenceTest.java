package com.magambell.server.supporters.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamCommandAdapter;
import com.magambell.server.supporters.adapter.out.persistence.SupportersTeamQueryAdapter;
import com.magambell.server.supporters.app.port.out.SupportersTeamCommandPort;
import com.magambell.server.supporters.app.port.out.SupportersTeamQueryPort;
import com.magambell.server.supporters.domain.entity.SupportersMember;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, SupportersTeamQueryAdapter.class, SupportersTeamCommandAdapter.class})
class SupportersTeamPersistenceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 3, 0);

    @Autowired private SupportersTeamCommandPort commandPort;
    @Autowired private SupportersTeamQueryPort queryPort;
    @Autowired private EntityManager entityManager;

    @Test
    @DisplayName("한 고객은 한 팀에만 소속될 수 있다")
    void allowsSingleTeamPerCustomer() {
        SupportersTeam first = commandPort.saveTeam(SupportersTeam.start("A팀", NOW));
        SupportersTeam second = commandPort.saveTeam(SupportersTeam.start("B팀", NOW));
        commandPort.addMembers(first, List.of(1L, 2L));

        assertRejected(() -> commandPort.addMembers(second, List.of(3L, 2L)), ErrorCode.SUPPORTERS_MEMBER_ALREADY_ASSIGNED);
    }

    @Test
    @DisplayName("팀에서 제외한 회원은 다른 팀에 들어갈 수 있고, 다른 팀의 소속은 제외되지 않는다")
    void movesAfterRemoval() {
        SupportersTeam first = commandPort.saveTeam(SupportersTeam.start("A팀", NOW));
        SupportersTeam second = commandPort.saveTeam(SupportersTeam.start("B팀", NOW));
        commandPort.addMembers(first, List.of(1L, 2L));
        commandPort.addMembers(second, List.of(3L));

        commandPort.removeMembers(first, List.of(1L, 3L));
        commandPort.addMembers(second, List.of(1L));

        assertThat(queryPort.findMemberUserIds(first.getId())).containsExactly(2L);
        assertThat(queryPort.findMemberUserIds(second.getId())).containsExactlyInAnyOrder(1L, 3L);
    }

    @Test
    @DisplayName("종료한 팀은 조회되지 않지만 활동 기간과 함께 남는다")
    void keepsEndedTeam() {
        SupportersTeam team = commandPort.saveTeam(SupportersTeam.start(" A팀 ", NOW));
        commandPort.addMembers(team, List.of(1L));
        commandPort.removeAllMembers(team);
        team.end(NOW.plusDays(30));
        commandPort.saveTeam(team);
        entityManager.clear();

        assertRejected(() -> queryPort.findActiveTeam(team.getId()), ErrorCode.SUPPORTERS_TEAM_NOT_FOUND);
        assertRejected(() -> queryPort.findActiveTeamForUpdate(team.getId()), ErrorCode.SUPPORTERS_TEAM_NOT_FOUND);
        SupportersTeam stored = entityManager.find(SupportersTeam.class, team.getId());
        assertThat(stored.getName()).isEqualTo("A팀");
        assertThat(stored.getStartedAt()).isEqualTo(NOW);
        assertThat(stored.getEndedAt()).isEqualTo(NOW.plusDays(30));
        assertThat(queryPort.findMemberUserIds(team.getId())).isEmpty();
        assertRejected(() -> stored.end(NOW.plusDays(31)), ErrorCode.INVALID_SUPPORTERS_TEAM);
        assertRejected(() -> SupportersMember.join(stored, 1L), ErrorCode.INVALID_SUPPORTERS_TEAM);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {" ", "123456789012345678901234567890123456789012345678901"})
    @DisplayName("빈 이름과 50자를 넘는 이름은 거부한다")
    void rejectsInvalidName(String name) {
        assertRejected(() -> SupportersTeam.start(name, NOW), ErrorCode.INVALID_SUPPORTERS_TEAM);
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class).extracting("errorCode").isEqualTo(expected.name());
    }
}
