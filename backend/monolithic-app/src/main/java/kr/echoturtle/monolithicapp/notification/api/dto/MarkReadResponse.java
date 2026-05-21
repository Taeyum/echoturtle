package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.MarkReadResult;

import java.util.UUID;

/**
 * 단건 알림 읽음 처리 API 응답 DTO.
 *
 * @param notificationId 처리된 알림 식별자
 * @param alreadyRead    true면 이전에 이미 읽음 처리된 알림 (멱등 확인용)
 * @since 2026-04-28
 */
public record MarkReadResponse(UUID notificationId, boolean alreadyRead) {

    /**
     * {@link MarkReadResult}로부터 API 응답 DTO를 생성한다.
     *
     * @param result 단건 읽음 처리 결과
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static MarkReadResponse from(final MarkReadResult result) {
        return new MarkReadResponse(result.id(), result.alreadyRead());
    }
}
