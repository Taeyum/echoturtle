package kr.echoturtle.monolithicapp.engagement.application.port.in;

import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;

import java.util.Optional;
import java.util.UUID;

/**
 * 쓰레기 검출 SSE relay payload 조회 port.
 *
 * @since 2026-05
 */
public interface TrashDetectionStreamQueryPort {

    /**
     * detectionId 로 SSE relay 대상 payload 를 조회한다.
     *
     * @param detectionId 쓰레기 검출 ID
     * @return relay 대상이면 payload, raid 미연결 또는 LOST 상태면 empty
     * @since 2026-05
     */
    Optional<TrashDetectionStreamPayload> findByDetectionId(UUID detectionId);
}
