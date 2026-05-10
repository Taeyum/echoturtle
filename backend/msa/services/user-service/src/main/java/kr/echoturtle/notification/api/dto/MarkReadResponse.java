package kr.echoturtle.notification.api.dto;

import java.util.UUID;

/**
 * 단건 알림 읽음 처리 API 응답 DTO.
 *
 * <p>monolith contract와 동일한 응답 구조를 유지한다.</p>
 *
 * @param notificationId 처리된 알림 식별자
 * @param alreadyRead    true면 이전에 이미 읽음 처리된 알림 (멱등 확인용)
 * @since 2026-05-10
 */
public record MarkReadResponse(UUID notificationId, boolean alreadyRead) {}
