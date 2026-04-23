package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 활동 기록 cursor 페이지네이션 응답 DTO.
 *
 * <p>{@code nextCursor}가 null이면 마지막 페이지이다.</p>
 *
 * @param activities 활동 로그 항목 목록
 * @param nextCursor 다음 페이지 cursor (UUIDv7, 마지막 페이지이면 null)
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-04-23
 */
public record ActivityLogCursorResponse(
        List<Entry> activities,
        UUID nextCursor,
        Boolean hasNext
) {

    /**
     * 개별 활동 로그 항목.
     *
     * @param logId        활동 로그 ID (UUIDv7 cursor 기준)
     * @param activityType 활동 유형
     * @param refId        참조 도메인 객체 ID
     * @param earnedPoints 획득 포인트
     * @param description  활동 설명
     * @param occurredAt   활동 발생 일시
     * @since 2026-04-23
     */
    public record Entry(
            UUID logId,
            ActivityType activityType,
            UUID refId,
            Integer earnedPoints,
            String description,
            OffsetDateTime occurredAt
    ) {

        /**
         * {@link ActivityLog} 엔티티에서 항목 DTO를 생성한다.
         *
         * @param l 활동 로그 엔티티
         * @return 항목 DTO
         * @since 2026-04-23
         */
        public static Entry from(final ActivityLog l) {
            return new Entry(
                    l.getId(),
                    l.getActivityType(),
                    l.getRefId(),
                    l.getEarnedPoints(),
                    l.getDescription(),
                    l.getOccurredAt()
            );
        }
    }
}
