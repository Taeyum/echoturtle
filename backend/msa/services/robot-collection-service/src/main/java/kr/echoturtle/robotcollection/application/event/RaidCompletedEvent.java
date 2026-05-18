package kr.echoturtle.robotcollection.application.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * engagement-service 가 발행하는 레이드 완료 이벤트 페이로드 — consumer 측 역직렬화 전용 record.
 *
 * <p>{@code participantUserIds} 등 불필요한 필드는 {@code @JsonIgnoreProperties(ignoreUnknown = true)} 로
 * 무시한다. robot-collection-service 는 raid_view 갱신에만 관심이 있다.</p>
 *
 * @param raidId      완료된 레이드 ID
 * @param raidType    레이드 유형 문자열 (OFFICIAL 또는 CITIZEN). null 허용 — 구버전 payload 후방 호환
 * @param completedAt 완료 일시
 * @since 2026-05-16
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RaidCompletedEvent(
        UUID raidId,
        String raidType,
        OffsetDateTime completedAt
) {
}
