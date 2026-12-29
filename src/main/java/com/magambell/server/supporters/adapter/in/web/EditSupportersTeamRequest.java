package com.magambell.server.supporters.adapter.in.web;

import com.magambell.server.supporters.app.port.in.request.EditSupportersTeamServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record EditSupportersTeamRequest(
        @Schema(description = "생략하면 기존 이름 유지", example = "아주대 B팀")
        @Size(max = 50, message = "팀 이름은 50자 이하여야 합니다.")
        String name,
        @Schema(description = "추가할 회원 ID. 생략하면 추가하지 않음")
        @Size(max = 100, message = "소속 회원은 한 번에 100명까지 선택할 수 있습니다.")
        Set<@NotNull(message = "회원 ID가 올바르지 않습니다.") Long> addUserIds,
        @Schema(description = "제외할 회원 ID. 생략하면 제외하지 않음")
        @Size(max = 100, message = "소속 회원은 한 번에 100명까지 선택할 수 있습니다.")
        Set<@NotNull(message = "회원 ID가 올바르지 않습니다.") Long> removeUserIds
) {
    public EditSupportersTeamServiceRequest toService() {
        return new EditSupportersTeamServiceRequest(name, addUserIds == null ? Set.of() : addUserIds,
                removeUserIds == null ? Set.of() : removeUserIds);
    }
}
