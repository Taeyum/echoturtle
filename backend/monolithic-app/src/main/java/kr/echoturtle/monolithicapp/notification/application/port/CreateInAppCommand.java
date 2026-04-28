package kr.echoturtle.monolithicapp.notification.application.port;

import kr.echoturtle.monolithicapp.notification.domain.NotificationType;

import java.util.Map;
import java.util.UUID;

/**
 * 인앱 알림 생성 커맨드 — 외부 도메인이 알림 생성 포트로 전달하는 입력 객체.
 *
 * <p>payload에 {@code "v"} 키를 포함하면 서비스 계층에서 {@link IllegalArgumentException}을 던진다.
 * payload가 null인 경우 빈 맵으로 처리된다.</p>
 *
 * @param userId  수신자 사용자 ID
 * @param type    알림 유형
 * @param title   알림 제목
 * @param body    알림 본문
 * @param linkUrl 연결 URL (nullable)
 * @param payload 추가 데이터 맵 (nullable)
 * @since 2026-04-28
 */
public record CreateInAppCommand(
        UUID userId,
        NotificationType type,
        String title,
        String body,
        String linkUrl,
        Map<String, Object> payload
) {
}
