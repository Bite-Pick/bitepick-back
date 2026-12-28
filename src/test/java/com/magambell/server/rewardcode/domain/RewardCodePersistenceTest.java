package com.magambell.server.rewardcode.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class})
class RewardCodePersistenceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 3, 0);

    @Autowired private EntityManager entityManager;

    @Test
    @DisplayName("등록·추천 관계·지급 이력을 연결해 저장하고 다시 조회한다")
    void savesReferralWithGrants() {
        var registration = register(personal("AAAA2222", 1L), 2L);
        entityManager.persist(Referral.of(registration));
        var issued = RewardGrant.issuedAtRegistration(registration, RewardRecipientRole.REGISTRANT, 10L, 1, 100L, NOW);
        entityManager.persist(issued);
        entityManager.persist(RewardGrant.awaitingFirstOrder(registration, RewardRecipientRole.INVITER, 20L, 3));
        entityManager.flush();
        entityManager.clear();

        RewardGrant found = entityManager.find(RewardGrant.class, issued.getId());
        assertThat(found.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
        assertThat(found.getRecipientId()).isEqualTo(2L);
        assertThat(found.getRegistration().getInviterId()).isEqualTo(1L);
        assertThat(found.getRegistration().getRewardSetting().getVersionNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("회원은 개인 코드를 하나만 가지며, 소유자가 없는 바이트픽 코드는 여러 개 만들 수 있다")
    void keepsOnePersonalCodePerOwner() {
        entityManager.persist(RewardCode.promotion(new RewardCodeText("PROMO1"), 1L, null, null, null));
        entityManager.persist(RewardCode.promotion(new RewardCodeText("PROMO2"), 1L, null, null, null));
        personal("AAAA2222", 1L);
        entityManager.flush();

        assertDuplicate(() -> personal("BBBB2222", 1L), "UK_REWARD_CODE_OWNER");
    }

    @Test
    @DisplayName("개인 코드와 바이트픽 코드는 같은 문자열을 사용할 수 없다")
    void keepsCodeUniqueAcrossTypes() {
        personal("AAAA2222", 1L);
        entityManager.flush();
        assertDuplicate(() -> entityManager.persist(
                RewardCode.promotion(new RewardCodeText("aaaa2222"), 1L, null, null, null)), "UK_REWARD_CODE_CODE");
    }

    @Test
    @DisplayName("친구 한 명은 서로 다른 추천인의 코드도 한 번만 등록할 수 있다")
    void keepsOneReferralPerInvitee() {
        entityManager.persist(Referral.of(register(personal("AAAA2222", 1L), 3L)));
        entityManager.flush();
        var second = register(personal("BBBB2222", 2L), 3L);
        assertDuplicate(() -> entityManager.persist(Referral.of(second)), "UK_REFERRAL_INVITEE");
    }

    @Test
    @DisplayName("서로를 추천하는 관계는 저장되지 않고, 한 추천인이 여러 친구를 추천하는 것은 허용한다")
    void rejectsMutualReferral() {
        RewardCode codeOfA = personal("AAAA2222", 1L);
        entityManager.persist(Referral.of(register(codeOfA, 2L)));
        entityManager.persist(Referral.of(register(codeOfA, 3L)));
        entityManager.flush();
        var reverse = register(personal("BBBB2222", 2L), 1L);
        assertDuplicate(() -> entityManager.persist(Referral.of(reverse)), "UK_REFERRAL_MEMBER_PAIR");
    }

    @Test
    @DisplayName("같은 등록 건의 단계·대상별 지급 이력은 하나만 저장한다")
    void keepsOneGrantPerStageAndRole() {
        var registration = register(personal("AAAA2222", 1L), 2L);
        entityManager.persist(RewardGrant.awaitingFirstOrder(registration, RewardRecipientRole.INVITER, 20L, 1));
        entityManager.flush();
        assertDuplicate(() -> entityManager.persist(
                RewardGrant.awaitingFirstOrder(registration, RewardRecipientRole.INVITER, 21L, 1)),
                "UK_REWARD_GRANT_STAGE_ROLE");
    }

    private RewardCode personal(String code, Long ownerId) {
        RewardCode rewardCode = RewardCode.personal(new RewardCodeText(code), ownerId);
        entityManager.persist(rewardCode);
        return rewardCode;
    }

    private CodeRegistration register(RewardCode code, Long registrantId) {
        var settings = entityManager.createQuery("from ReferralRewardSetting", ReferralRewardSetting.class).getResultList();
        ReferralRewardSetting setting;
        if (settings.isEmpty()) {
            setting = ReferralRewardSetting.builder().versionNumber(1).enabled(true).registrationInviterPolicyId(10L).build();
            entityManager.persist(setting);
        } else {
            setting = settings.getFirst();
        }
        var registration = CodeRegistration.referral(code, registrantId, setting, NOW);
        entityManager.persist(registration);
        return registration;
    }

    private void assertDuplicate(Runnable save, String constraint) {
        assertThatThrownBy(() -> {
            save.run();
            entityManager.flush();
        }).isInstanceOf(ConstraintViolationException.class).hasMessageContaining(constraint);
    }
}
