package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.jpa.replay;

import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashDetectionReplayPort;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaEntity;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * {@link RaidTrashDetectionReplayPort} 의 JPA 구현체.
 *
 * <p>Last-Event-ID(detectionId UUIDv7)를 기준으로 미수신 구간을 조회하여
 * replay 대상 이벤트 목록을 반환한다.
 * {@code lastEventId} 가 null·blank·UUID 파싱 불가인 경우 예외를 던지지 않고
 * 빈 목록을 반환하므로 SSE 연결 자체는 유지된다.</p>
 *
 * <p>조회 조건: {@code raidId = ? AND id > ? AND detection_status <> 'LOST' ORDER BY id ASC LIMIT 100}</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrashDetectionReplayAdapter implements RaidTrashDetectionReplayPort {

    private static final String EXCLUDED_STATUS = "LOST";

    private final TrashDetectionJpaRepository repository;
    private final SseMetrics sseMetrics;

    /**
     * 지정 레이드에서 {@code lastEventId} 이후 미수신 검출 이벤트를 최대 100건 반환한다.
     *
     * <p>다음 조건 중 하나라도 해당하면 빈 목록을 반환한다 (예외 미발생):
     * <ul>
     *   <li>{@code raidId} 가 null</li>
     *   <li>{@code lastEventId} 가 null 또는 blank</li>
     *   <li>{@code lastEventId} 가 UUID 형식이 아닌 경우</li>
     * </ul>
     * </p>
     *
     * @param raidId      레이드 ID
     * @param lastEventId 마지막으로 수신한 SSE event id (detectionId UUIDv7 문자열)
     * @return replay 대상 이벤트 목록 (id 오름차순, 최대 100건), 조건 미충족 시 {@link List#of()}
     * @since 2026-05
     */
    @Override
    public List<ReplayItem> findAfter(final UUID raidId, final String lastEventId) {
        if (raidId == null || lastEventId == null || lastEventId.isBlank()) {
            this.sseMetrics.incrementReplayCalls(false);
            return List.of();
        }
        final UUID lastDetectionId;
        try {
            lastDetectionId = UUID.fromString(lastEventId);
        } catch (final IllegalArgumentException e) {
            log.debug("Last-Event-ID 파싱 실패 — replay 건너뜀 raidId={} lastEventId={}", raidId, lastEventId);
            this.sseMetrics.incrementReplayCalls(false);
            return List.of();
        }
        try {
            final List<TrashDetectionJpaEntity> rows = this.repository
                    .findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
                            raidId, lastDetectionId, EXCLUDED_STATUS);
            final List<ReplayItem> items = rows.stream()
                    .map(this::toReplayItem)
                    .toList();
            this.sseMetrics.incrementReplayCalls(!items.isEmpty());
            return items;
        } catch (final RuntimeException e) {
            this.sseMetrics.incrementReplayCalls(false);
            throw e;
        }
    }

    private ReplayItem toReplayItem(final TrashDetectionJpaEntity entity) {
        final TrashDetectionStreamPayload payload = new TrashDetectionStreamPayload(
                entity.getRaidId(),
                entity.getId(),
                entity.getClassId(),
                entity.getClassName(),
                entity.getConfidence().doubleValue(),
                entity.getDetectionStatus(),
                entity.getObservedAt(),
                entity.getReceivedAt(),
                entity.getImageUrl()
        );
        return new ReplayItem(entity.getId().toString(), payload);
    }
}
