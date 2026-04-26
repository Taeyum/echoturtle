package kr.echoturtle.monolithicapp.notification.api.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 알림 목록 페이징 응답 DTO.
 *
 * <p>프런트 {@code PagedResponse<T>} 인터페이스에 맞춘 응답 형식이며
 * 백엔드 표준 {@code engagement.dto.PageResponse}와 다르다
 * (정식 알림 도메인 구현 시 표준 정렬 여부 별도 논의).</p>
 *
 * <p>stub 단계에서는 {@link #empty(int, int)} factory를 통해
 * 빈 목록과 {@code totalCount: 0}을 반환한다.</p>
 *
 * @param items      알림 항목 목록
 * @param totalCount 전체 알림 수
 * @param page       현재 페이지 번호 (1-based)
 * @param size       페이지 크기
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-04-27
 */
public record NotificationListResponse(
        List<NotificationItem> items,
        long totalCount,
        int page,
        int size,
        boolean hasNext
) {

    /**
     * 빈 알림 목록 응답을 생성한다.
     *
     * @param page 현재 페이지 번호 (1-based)
     * @param size 페이지 크기
     * @return 빈 목록, totalCount=0, hasNext=false 인 응답
     * @since 2026-04-27
     */
    public static NotificationListResponse empty(final int page, final int size) {
        return new NotificationListResponse(List.of(), 0L, page, size, false);
    }

    /**
     * 개별 알림 항목 DTO.
     *
     * @param notificationId 알림 식별자
     * @param type           알림 유형
     * @param title          알림 제목
     * @param body           알림 본문
     * @param linkUrl        알림 연결 URL
     * @param isRead         읽음 여부
     * @param readAt         읽은 시각 (읽지 않은 경우 null)
     * @param createdAt      생성 시각
     * @since 2026-04-27
     */
    public record NotificationItem(
            String notificationId,
            String type,
            String title,
            String body,
            String linkUrl,
            boolean isRead,
            OffsetDateTime readAt,
            OffsetDateTime createdAt
    ) {
    }
}
