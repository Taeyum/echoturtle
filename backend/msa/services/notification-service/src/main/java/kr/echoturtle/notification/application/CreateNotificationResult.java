package kr.echoturtle.notification.application;

import java.util.UUID;

/**
 * Admin 알림 생성 서비스 처리 결과를 나타내는 sealed 타입.
 *
 * <p>신규 발송인지 dedup 충돌인지를 타입 수준에서 구분한다.
 * 호출자는 pattern matching switch 로 두 경우를 exhaustive 하게 처리해야 한다.</p>
 *
 * @since 2026-05-17
 */
public sealed interface CreateNotificationResult
        permits CreateNotificationResult.Inserted, CreateNotificationResult.Existing {

    /**
     * 결과 알림의 ID 를 반환한다.
     *
     * @return 알림 UUID
     * @since 2026-05-17
     */
    UUID notificationId();

    /**
     * 신규 발송 결과.
     *
     * @param notificationId 신규 생성된 알림 ID
     * @since 2026-05-17
     */
    record Inserted(UUID notificationId) implements CreateNotificationResult {
    }

    /**
     * dedup 충돌 결과 (기존 알림 반환).
     *
     * @param notificationId 기존 알림 ID
     * @since 2026-05-17
     */
    record Existing(UUID notificationId) implements CreateNotificationResult {
    }
}
