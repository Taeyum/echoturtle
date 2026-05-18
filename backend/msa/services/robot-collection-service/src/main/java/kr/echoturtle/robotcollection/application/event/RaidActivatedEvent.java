package kr.echoturtle.robotcollection.application.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * engagement-service 가 발행하는 레이드 활성화 이벤트 페이로드 — consumer 측 역직렬화 전용 record.
 *
 * <p>{@code raidType} 필드는 out-of-order 이벤트 도달 시나리오에서 created 이벤트 없이도
 * raid_view upsert 가 가능하도록 payload 에 포함된다.</p>
 *
 * @param raidId      활성화된 레이드 ID
 * @param raidType    레이드 유형 문자열 (OFFICIAL 또는 CITIZEN). null 허용 — 구버전 payload 후방 호환
 * @param activatedAt 활성화 일시
 * @since 2026-05-16
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RaidActivatedEvent(
        UUID raidId,
        String raidType,
        OffsetDateTime activatedAt
) {
}
