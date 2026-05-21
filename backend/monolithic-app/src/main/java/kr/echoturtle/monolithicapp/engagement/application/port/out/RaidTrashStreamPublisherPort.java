package kr.echoturtle.monolithicapp.engagement.application.port.out;

import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;

import java.util.UUID;

/**
 * 레이드 쓰레기 검출 SSE 이벤트 발행을 추상화하는 outbound port.
 *
 * @since 2026-05
 */
public interface RaidTrashStreamPublisherPort {

    /**
     * 특정 레이드의 활성 SSE 구독자에게 쓰레기 검출 이벤트를 발행한다.
     *
     * @param raidId  발행 대상 레이드 ID
     * @param eventId SSE event id
     * @param payload event data
     * @since 2026-05
     */
    void publish(UUID raidId, String eventId, TrashDetectionStreamPayload payload);
}
