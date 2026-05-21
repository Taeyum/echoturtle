package kr.echoturtle.notification.api.dto;

import java.util.List;

/**
 * 알림 cursor 목록 조회 API 응답 DTO.
 *
 * <p>monolith frontend/runtime contract와 동일한 envelope 구조를 유지한다.</p>
 *
 * @param items      현재 페이지 알림 목록
 * @param nextCursor 다음 페이지 cursor (null이면 마지막 페이지)
 * @param hasMore    추가 페이지 존재 여부
 * @since 2026-05-10
 */
public record NotificationListResponse(
        List<NotificationResponse> items,
        String nextCursor,
        boolean hasMore
) {}
