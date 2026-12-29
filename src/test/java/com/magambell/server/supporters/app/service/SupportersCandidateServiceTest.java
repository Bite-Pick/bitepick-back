package com.magambell.server.supporters.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.supporters.adapter.out.persistence.SupportersCandidateQueryAdapter;
import com.magambell.server.supporters.app.port.in.SupportersCandidateUseCase;
import com.magambell.server.supporters.app.port.out.response.SupportersCandidateDTO;
import com.magambell.server.supporters.domain.entity.SupportersMember;
import com.magambell.server.supporters.domain.entity.SupportersTeam;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, SupportersCandidateService.class, SupportersCandidateQueryAdapter.class})
class SupportersCandidateServiceTest {

    @Autowired private SupportersCandidateUseCase candidateUseCase;
    @Autowired private EntityManager entityManager;

    private User withCode;
    private User withoutCode;

    @BeforeEach
    void setUp() {
        withCode = persist(customer("kim"));
        withCode.editNickName("바이트왕");
        entityManager.persist(RewardCode.personal(new RewardCodeText("AB2CD3EF"), withCode.getId()));
        withoutCode = persist(customer("lee"));
        User assigned = persist(customer("kim-assigned"));
        SupportersTeam team = SupportersTeam.start("A팀", LocalDateTime.of(2026, 1, 1, 0, 0));
        entityManager.persist(team);
        entityManager.persist(SupportersMember.join(team, assigned.getId()));
        persist(customer("kim-withdrawn")).withdraw();
        persist(user("kim-owner", UserRole.OWNER));
    }

    @Test
    @DisplayName("소속 팀이 없는 활성 고객만 개인 추천코드와 함께 제공한다")
    void findsSelectableCustomers() {
        assertThat(search(null)).extracting(SupportersCandidateDTO::userId)
                .containsExactly(withoutCode.getId(), withCode.getId());
        assertThat(search("kim")).singleElement().isEqualTo(new SupportersCandidateDTO(withCode.getId(), "kim", "바이트왕",
                "kim@example.com", "AB2CD3EF"));
        assertThat(search("lee")).singleElement().extracting(SupportersCandidateDTO::personalCode).isNull();
    }

    @Test
    @DisplayName("닉네임·이메일·추천코드로도 찾고 페이지를 나눠도 전체 건수를 유지한다")
    void searchesByIdentifiers() {
        assertThat(search("바이트")).hasSize(1);
        assertThat(search("LEE@example")).hasSize(1);
        assertThat(search("ab2c")).hasSize(1);
        assertThat(search("없는 회원")).isEmpty();
        var page = candidateUseCase.searchCandidates(null, 2, 1);
        assertThat(page.getContent()).extracting(SupportersCandidateDTO::userId).containsExactly(withCode.getId());
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    private List<SupportersCandidateDTO> search(String keyword) {
        return candidateUseCase.searchCandidates(keyword, 1, 20).getContent();
    }

    private User persist(User user) {
        entityManager.persist(user);
        return user;
    }
}
