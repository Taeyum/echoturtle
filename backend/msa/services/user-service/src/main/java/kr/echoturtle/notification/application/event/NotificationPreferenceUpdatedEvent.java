package kr.echoturtle.notification.application.event;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * NotificationPreference 변경 projection 이벤트 payload.
 *
 * <p>topic: {@code turtle.user.notification-preference.updated.v1}
 * ({@link kr.echoturtle.common.event.TurtleTopics#NOTIFICATION_PREFERENCE_UPDATED_V1} SSoT).</p>
 *
 * <p>모든 필드가 변경 후 최신 상태를 담는 full snapshot 패턴이다.
 * consumer 가 어떤 필드가 변경되었는지 판단할 필요 없이 upsert 로 read-model 을 갱신한다.</p>
 *
 * @param userId            사용자 ID
 * @param raidEventsEnabled 레이드 이벤트 알림 활성화 여부
 * @param chatEventsEnabled 채팅 이벤트 알림 활성화 여부
 * @param systemEnabled     시스템 알림 활성화 여부
 * @param webPushEnabled    Web Push 수신 활성화 여부
 * @param updatedAt         변경 시각
 * @since 2026-05-16
 */
public record NotificationPreferenceUpdatedEvent(
        UUID userId,
        boolean raidEventsEnabled,
        boolean chatEventsEnabled,
        boolean systemEnabled,
        boolean webPushEnabled,
        OffsetDateTime updatedAt
) {}
