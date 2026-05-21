package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.List;

/**
 * 알림 목록 페이지 응답 DTO.
 *
 * @param items      현재 페이지 알림 목록
 * @param nextCursor 다음 페이지 cursor 문자열 (nullable — null이면 마지막 페이지)
 * @param hasMore    다음 페이지 존재 여부
 * @since 2026-04-28
 */
public record NotificationPage(
        List<NotificationView> items,
        String nextCursor,
        boolean hasMore
) {
}
