package kr.echoturtle.engagement.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityLogType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 활동 로그 API 응답 DTO.
 *
 * @since 2026-05-17
 */
public final class ActivityLogResponse {

    private ActivityLogResponse() {
    }

    /**
     * 활동 로그 단건 항목 응답.
     *
     * @param id        활동 로그 ID
     * @param type      활동 유형
     * @param payload   활동 세부 데이터
     * @param createdAt 활동 발생 시각
     * @since 2026-05-17
     */
    public record Item(
            UUID id,
            ActivityLogType type,
            JsonNode payload,
            Instant createdAt
    ) {

        /**
         * {@link ActivityLog} 엔티티로부터 응답 항목을 생성한다.
         *
         * @param log 활동 로그 엔티티
         * @return 응답 항목
         * @since 2026-05-17
         */
        public static Item from(final ActivityLog log) {
            return new Item(
                    log.getId(),
                    log.getType(),
                    log.getPayload(),
                    log.getCreatedAt()
            );
        }
    }

    /**
     * 활동 로그 cursor pagination 응답.
     *
     * @param items      활동 로그 항목 목록
     * @param nextCursor 다음 페이지 cursor (없으면 null)
     * @since 2026-05-17
     */
    public record Cursor(
            List<Item> items,
            UUID nextCursor
    ) {
    }
}
