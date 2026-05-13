package kr.echoturtle.monolithicapp.engagement.application.port.out;

import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;

import java.util.List;
import java.util.UUID;

/**
 * Last-Event-ID 기반 쓰레기 검출 SSE replay 조회를 추상화하는 outbound port.
 *
 * @since 2026-05
 */
public interface RaidTrashDetectionReplayPort {

    /**
     * 특정 레이드에서 lastEventId 이후의 replay 대상 이벤트를 조회한다.
     *
     * @param raidId      레이드 ID
     * @param lastEventId 마지막으로 수신한 SSE event id
     * @return replay 대상 이벤트 목록
     * @since 2026-05
     */
    List<ReplayItem> findAfter(UUID raidId, String lastEventId);

    /**
     * Replay 대상 SSE 이벤트.
     *
     * @param eventId SSE event id
     * @param payload event data
     * @since 2026-05
     */
    record ReplayItem(String eventId, TrashDetectionStreamPayload payload) {
    }
}
