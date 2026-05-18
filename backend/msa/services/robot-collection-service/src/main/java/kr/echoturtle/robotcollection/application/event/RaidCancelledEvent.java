package kr.echoturtle.robotcollection.application.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * engagement-service 가 발행하는 레이드 취소 이벤트 페이로드 — consumer 측 역직렬화 전용 record.
 *
 * <p>자동 취소(SCHEDULED → CANCELLED) 와 수동 취소(ACTIVE → CANCELLED) 모두 이 record 로 역직렬화한다.
 * {@code participantUserIds} 등 불필요한 필드는 {@code @JsonIgnoreProperties(ignoreUnknown = true)} 로
 * 무시한다.</p>
 *
 * @param raidId      취소된 레이드 ID
 * @param raidType    레이드 유형 문자열 (OFFICIAL 또는 CITIZEN). null 허용 — 구버전 payload 후방 호환
 * @param cancelledAt 취소 일시
 * @since 2026-05-16
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RaidCancelledEvent(
        UUID raidId,
        String raidType,
        OffsetDateTime cancelledAt
) {
}
