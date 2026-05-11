package kr.echoturtle.engagement.application.event;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드가 SCHEDULED → ACTIVE 상태로 활성화되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.raid.lifecycle.v1} 토픽에 발행된다.</p>
 *
 * @param raidId      활성화된 레이드 ID
 * @param activatedAt 활성화 일시
 * @since 2026-05-11
 */
public record RaidActivatedEvent(
        UUID raidId,
        OffsetDateTime activatedAt
) {
}
