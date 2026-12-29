package com.magambell.server.supporters.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** 고객 회원의 현재 소속. 변경 이력은 남기지 않으므로 팀에서 제외하거나 팀이 종료되면 행을 삭제한다. */
@Getter
@Entity
@Immutable
@Table(name = "supporters_member", uniqueConstraints =
        @UniqueConstraint(name = "uk_supporters_member_user", columnNames = "user_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportersMember extends BaseTimeEntity {

    @Id
    @Tsid
    @Column(name = "supporters_member_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supporters_team_id", nullable = false, updatable = false)
    private SupportersTeam team;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    private SupportersMember(SupportersTeam team, Long userId) {
        if (team == null || team.getEndedAt() != null || userId == null || userId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
        this.team = team;
        this.userId = userId;
    }

    public static SupportersMember join(SupportersTeam team, Long userId) {
        return new SupportersMember(team, userId);
    }
}
