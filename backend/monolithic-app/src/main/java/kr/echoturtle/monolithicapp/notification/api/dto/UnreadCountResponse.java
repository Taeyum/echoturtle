package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.UnreadCountView;

/**
 * 읽지 않은 알림 수 API 응답 DTO.
 *
 * @param count 읽지 않은 알림 수 ({@code read_at IS NULL} 집계)
 * @since 2026-04-28
 */
public record UnreadCountResponse(long count) {

    /**
     * {@link UnreadCountView}로부터 API 응답 DTO를 생성한다.
     *
     * @param view 읽지 않은 알림 수 뷰
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static UnreadCountResponse from(final UnreadCountView view) {
        return new UnreadCountResponse(view.count());
    }
}
