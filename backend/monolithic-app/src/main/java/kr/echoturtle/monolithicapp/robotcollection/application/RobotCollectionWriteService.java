package kr.echoturtle.monolithicapp.robotcollection.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.robotcollection.domain.CollectionEvent;
import kr.echoturtle.monolithicapp.robotcollection.domain.DensityLevel;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import kr.echoturtle.monolithicapp.robotcollection.event.CollectionRecordedEvent;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * 수거 이벤트 쓰기 서비스 — MQTT 핸들러 또는 REST 수신 진입점에서 호출한다.
 *
 * <p>수거 이벤트를 저장한 뒤 {@link CollectionRecordedEvent}를 발행하여
 * {@link kr.echoturtle.monolithicapp.robotcollection.event.listener.CollectionEventListener}가
 * 히트맵 타일을 비동기로 갱신하도록 한다.</p>
 *
 * <p>현재 MQTT 핸들러가 구현되지 않아 이 서비스의 직접 호출 진입점은 없다.
 * 향후 MQTT 메시지 수신 핸들러에서 본 서비스의 {@link #record} 메서드를 호출한다.</p>
 *
 * @since 2026-04-24
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class RobotCollectionWriteService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CollectionEventRepository collectionEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 수거 이벤트를 저장하고 {@link CollectionRecordedEvent}를 발행한다.
     *
     * <p>트랜잭션 커밋 후 {@link CollectionRecordedEvent}가 발행되어
     * {@link kr.echoturtle.monolithicapp.robotcollection.event.listener.CollectionEventListener}가
     * 히트맵 타일 카운트를 증분한다.
     * {@code raidId}가 null이면 레이드 외 수거로 처리하며, 히트맵 갱신은 SKIP된다.</p>
     *
     * @param robotDeviceId 수거 로봇 디바이스 ID
     * @param raidId        연관 레이드 ID (레이드 외 수거 시 null)
     * @param trashType     수거된 쓰레기 유형
     * @param count         수거 개수 (null이면 1)
     * @param occurredAt    수거 발생 시각 (UTC)
     * @param tileId        히트맵 타일 식별자 문자열 (예: "14/13754/6215")
     * @param lat           수거 위치 위도 (nullable)
     * @param lng           수거 위치 경도 (nullable)
     * @since 2026-04-24
     */
    @Transactional
    public void record(
            final UUID robotDeviceId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final OffsetDateTime occurredAt,
            final String tileId,
            final Double lat,
            final Double lng) {
        Objects.requireNonNull(robotDeviceId, "robotDeviceId는 null일 수 없습니다.");
        Objects.requireNonNull(trashType, "trashType은 null일 수 없습니다.");
        Objects.requireNonNull(occurredAt, "occurredAt은 null일 수 없습니다.");
        Objects.requireNonNull(tileId, "tileId는 null일 수 없습니다.");

        CollectionEvent event = CollectionEvent.builder()
                .id(this.uuidV7Generator.next())
                .robotDeviceId(robotDeviceId)
                .raidId(raidId)
                .trashType(trashType)
                .count(count)
                .occurredAt(occurredAt)
                .tileId(tileId)
                .lat(lat)
                .lng(lng)
                .build();

        this.collectionEventRepository.save(event);

        LocalDate tileDay = occurredAt.atZoneSameInstant(KST).toLocalDate();
        int delta = event.getCount();
        double tileLat = lat != null ? lat : 0.0;
        double tileLng = lng != null ? lng : 0.0;

        this.eventPublisher.publishEvent(new CollectionRecordedEvent(
                event.getId(),
                raidId,
                tileId,
                tileLat,
                tileLng,
                trashType.name(),
                tileDay,
                DensityLevel.LOW.name(),
                delta
        ));

        log.debug("수거 이벤트 저장 완료 — id={}, raidId={}, tileId={}", event.getId(), raidId, tileId);
    }
}
