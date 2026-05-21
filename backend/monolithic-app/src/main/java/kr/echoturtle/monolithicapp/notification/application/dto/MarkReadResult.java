package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.UUID;

/**
 * 단건 읽음 처리 결과 DTO.
 *
 * @param id          알림 ID
 * @param alreadyRead 이미 읽은 알림 여부 (true면 이미 읽음 상태였음)
 * @since 2026-04-28
 */
public record MarkReadResult(UUID id, boolean alreadyRead) {
}
