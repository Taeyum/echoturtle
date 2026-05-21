package kr.echoturtle.monolithicapp.notification.application.port;

import java.util.UUID;

/**
 * 알림 ID 값 객체 — 생성된 알림의 식별자를 감싼다.
 *
 * @param value 알림 UUID
 * @since 2026-04-28
 */
public record NotificationId(UUID value) {
}
