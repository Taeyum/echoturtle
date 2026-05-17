package kr.echoturtle.notification.application;

import java.util.Map;
import java.util.UUID;

/**
 * Admin 알림 생성 애플리케이션 커맨드.
 *
 * <p>API 레이어에서 도메인 서비스로 전달되는 불변 커맨드 객체다.</p>
 *
 * @param userId  수신 사용자 ID
 * @param type    알림 유형 코드
 * @param title   알림 제목 (최대 200자)
 * @param body    알림 본문 (최대 1000자)
 * @param linkUrl 클릭 시 이동 URL; 없으면 null
 * @param payload 확장 데이터 맵; null 이면 빈 맵
 * @since 2026-05-17
 */
public record CreateNotificationCommand(
        UUID userId,
        String type,
        String title,
        String body,
        String linkUrl,
        Map<String, Object> payload
) {
}
