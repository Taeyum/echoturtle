package kr.echoturtle.notification.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

/**
 * Admin 알림 생성 요청 DTO.
 *
 * <p>SUPER_ADMIN 역할을 가진 관리자가 특정 사용자에게 알림을 직접 발송할 때 사용한다.
 * Bean Validation 으로 1차 검증 후, 서비스 레이어에서 dedup_key 중복 여부를 확인한다.</p>
 *
 * @param userId  수신 사용자 ID
 * @param type    알림 유형 코드 ({@link kr.echoturtle.notification.domain.NotificationType} 값)
 * @param title   알림 제목 (최대 200자)
 * @param body    알림 본문 (최대 1000자)
 * @param linkUrl 클릭 시 이동 URL (최대 2048자); 없으면 null
 * @param payload 확장 데이터 맵; null 이면 빈 맵으로 처리
 * @since 2026-05-17
 */
public record CreateNotificationRequest(
        @NotNull UUID userId,
        @NotBlank String type,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 1000) String body,
        @Size(max = 2048) String linkUrl,
        Map<String, Object> payload
) {
}
