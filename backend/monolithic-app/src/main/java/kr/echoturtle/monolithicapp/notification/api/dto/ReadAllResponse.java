package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.MarkAllReadResult;

/**
 * 일괄 읽음 처리 API 응답 DTO.
 *
 * @param updated 본 호출로 새로 읽음 처리된 알림 수 (모두 읽은 상태라면 0)
 * @since 2026-04-28
 */
public record ReadAllResponse(int updated) {

    /**
     * {@link MarkAllReadResult}로부터 API 응답 DTO를 생성한다.
     *
     * @param result 일괄 읽음 처리 결과
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static ReadAllResponse from(final MarkAllReadResult result) {
        return new ReadAllResponse(result.updated());
    }
}
