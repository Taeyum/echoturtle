package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPage;

import java.util.List;

/**
 * 알림 cursor 목록 조회 API 응답 DTO.
 *
 * @param items      현재 페이지 알림 목록
 * @param nextCursor 다음 페이지 cursor (opaque base64url, null이면 마지막 페이지)
 * @param hasMore    추가 페이지 존재 여부
 * @since 2026-04-28
 */
public record NotificationListResponse(
        List<NotificationDto> items,
        String nextCursor,
        boolean hasMore
) {

    /**
     * {@link NotificationPage}로부터 API 응답 DTO를 생성한다.
     *
     * @param page 알림 페이지 조회 결과
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static NotificationListResponse from(final NotificationPage page) {
        final List<NotificationDto> items = page.items().stream()
                .map(NotificationDto::from)
                .toList();
        return new NotificationListResponse(items, page.nextCursor(), page.hasMore());
    }
}
