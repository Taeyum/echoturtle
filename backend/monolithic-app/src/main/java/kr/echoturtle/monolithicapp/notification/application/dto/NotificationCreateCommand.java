package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.Map;
import java.util.UUID;

/**
 * 관리자 알림 생성 커맨드.
 *
 * @param userId  알림 수신자 사용자 ID
 * @param type    알림 유형 문자열
 * @param title   알림 제목
 * @param body    알림 본문
 * @param linkUrl 연결 URL (nullable)
 * @param payload 추가 데이터 맵
 * @since 2026-05-07
 */
public record NotificationCreateCommand(
        UUID userId,
        String type,
        String title,
        String body,
        String linkUrl,
        Map<String, Object> payload
) {
}
