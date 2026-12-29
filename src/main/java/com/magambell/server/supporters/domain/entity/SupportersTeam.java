package com.magambell.server.supporters.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 서포터즈 팀. 등록부터 삭제까지가 활동 기간이며, 삭제한 팀도 종료 시각과 함께 남긴다. 시각은 UTC이다. */
@Getter
@Entity
@Table(name = "supporters_team")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportersTeam extends BaseTimeEntity {

    public static final int MAX_NAME_LENGTH = 50;

    @Id
    @Tsid
    @Column(name = "supporters_team_id")
    private Long id;

    @Column(nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Column(nullable = false, updatable = false)
    private LocalDateTime startedAt;

    // 활동 중이면 null이다.
    private LocalDateTime endedAt;

    private SupportersTeam(String name, LocalDateTime startedAt) {
        if (startedAt == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
        rename(name);
        this.startedAt = startedAt;
    }

    public static SupportersTeam start(String name, LocalDateTime now) {
        return new SupportersTeam(name, now);
    }

    public void rename(String name) {
        if (name == null || name.isBlank() || name.strip().length() > MAX_NAME_LENGTH) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
        this.name = name.strip();
    }

    public void end(LocalDateTime now) {
        if (now == null || endedAt != null) {
            throw new InvalidRequestException(ErrorCode.INVALID_SUPPORTERS_TEAM);
        }
        endedAt = now;
    }
}
