package kr.echoturtle.engagement.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 거북이 활동 이력 cursor 페이지네이션 응답 DTO 컨테이너.
 *
 * <p>monolithic {@code ActivityLogCursorResponse} 와 구조적으로 동일하나,
 * MSA engagement-service 의 participation 이벤트 소스를 기반으로 구성된다.</p>
 *
 * @since 2026-05-18
 */
public final class TurtleActivityResponse {

    private TurtleActivityResponse() {}

    /**
     * 활동 이력 cursor 페이지네이션 응답.
     *
     * <p>{@code nextCursor} 가 null 이면 마지막 페이지이다.</p>
     *
     * @param activities 활동 항목 목록
     * @param nextCursor 다음 페이지 cursor (UUIDv7, 마지막 페이지면 null)
     * @param hasNext    다음 페이지 존재 여부
     * @since 2026-05-18
     */
    public record Page(
            List<Item> activities,
            UUID nextCursor,
            Boolean hasNext
    ) {}

    /**
     * 활동 이력 개별 항목.
     *
     * @param logId        항목 ID (cursor 기준, UUIDv7)
     * @param activityType 활동 유형 문자열
     * @param refId        참조 도메인 객체 ID (nullable)
     * @param earnedPoints 획득 포인트
     * @param description  활동 설명 (nullable)
     * @param occurredAt   활동 발생 일시
     * @since 2026-05-18
     */
    public record Item(
            UUID logId,
            String activityType,
            UUID refId,
            Integer earnedPoints,
            String description,
            OffsetDateTime occurredAt
    ) {}
}
