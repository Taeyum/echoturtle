package kr.echoturtle.monolithicapp.notification.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateCommand;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 관리자 알림 생성 요청 DTO.
 *
 * @param userId  알림 수신자 사용자 ID
 * @param type    알림 유형
 * @param title   알림 제목
 * @param body    알림 본문
 * @param linkUrl 연결 URL (nullable)
 * @param payload 추가 데이터 맵
 * @since 2026-05-07
 */
public record CreateNotificationRequest(
        @NotNull
        UUID userId,

        @NotBlank
        String type,

        @NotBlank
        @Size(max = 200)
        String title,

        @NotBlank
        @Size(max = 1000)
        String body,

        @Size(max = 2048)
        String linkUrl,

        Map<String, Object> payload
) {

    /**
     * application command로 변환한다.
     *
     * @return 알림 생성 커맨드
     * @since 2026-05-07
     */
    public NotificationCreateCommand toCommand() {
        return new NotificationCreateCommand(
                this.userId,
                this.type.strip(),
                this.title.strip(),
                this.body.strip(),
                this.linkUrl == null ? null : this.linkUrl.strip(),
                this.payload == null ? Map.of() : new LinkedHashMap<>(this.payload)
        );
    }
}
