package kr.echoturtle.robotcollection.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.robotcollection.domain.CollectionEvent;
import kr.echoturtle.robotcollection.domain.CollectionSource;
import kr.echoturtle.robotcollection.domain.TrashType;
import kr.echoturtle.robotcollection.infrastructure.persistence.CollectionEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 수거 이벤트 애플리케이션 서비스 — 로봇 자동 수거 및 시민 신고 수거 이벤트를 기록하고 조회한다.
 *
 * <p>클래스 레벨 {@code @Transactional(readOnly = true)}가 적용된다.
 * 쓰기 메서드는 메서드 레벨 {@code @Transactional}로 readOnly 를 오버라이드한다.</p>
 *
 * <p>외부 API 호출 및 Kafka 이벤트 발행은 트랜잭션 밖에서 수행해야 한다.
 * 현재 버전에서는 도메인 이벤트 발행 연동이 없으며, 후속 이슈에서 Outbox 패턴으로 추가한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionEventService {

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

    private final CollectionEventRepository repository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 로봇 자동 수거 이벤트를 저장한다.
     *
     * <p>{@code ROBOT_AUTO} source로 저장되며, {@code robotId} 는 필수이다.</p>
     *
     * @param robotId     수거 로봇 디바이스 ID (not null)
     * @param raidId      연관 레이드 ID. 레이드 외 수거 시 null 허용
     * @param trashType   수거된 쓰레기 유형 (not null)
     * @param count       수거 개수. null 이면 1 적용
     * @param weightG     수거 무게(그램). nullable
     * @param collectedAt 수거 발생 시각 UTC (not null)
     * @return 저장된 수거 이벤트
     * @throws NullPointerException     robotId, trashType, collectedAt 중 하나가 null 인 경우
     * @throws IllegalArgumentException ROBOT_AUTO 불변식 위반 시 (robotId null 방어)
     * @since 2026-05-12
     */
    @Transactional
    public CollectionEvent recordRobotCollection(
            final UUID robotId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final Integer weightG,
            final OffsetDateTime collectedAt) {
        return this.recordRobotCollection(robotId, raidId, trashType, count, weightG, collectedAt, null, null);
    }

    /**
     * 로봇 자동 수거 이벤트를 위치와 함께 저장한다.
     *
     * @param robotId     수거 로봇 디바이스 ID (not null)
     * @param raidId      연관 레이드 ID. 레이드 외 수거 시 null 허용
     * @param trashType   수거된 쓰레기 유형 (not null)
     * @param count       수거 개수. null 이면 1 적용
     * @param weightG     수거 무게(그램). nullable
     * @param collectedAt 수거 발생 시각 UTC (not null)
     * @param latitude    위도. longitude 와 함께 null 이거나 함께 값이 있어야 한다
     * @param longitude   경도. latitude 와 함께 null 이거나 함께 값이 있어야 한다
     * @return 저장된 수거 이벤트
     * @since 2026-05-12
     */
    @Transactional
    public CollectionEvent recordRobotCollection(
            final UUID robotId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final Integer weightG,
            final OffsetDateTime collectedAt,
            final Double latitude,
            final Double longitude) {
        Objects.requireNonNull(robotId, "robotId는 null일 수 없습니다.");
        Objects.requireNonNull(trashType, "trashType은 null일 수 없습니다.");
        Objects.requireNonNull(collectedAt, "collectedAt은 null일 수 없습니다.");
        final Point location = buildLocation(latitude, longitude);

        final CollectionEvent event = CollectionEvent.builder()
                .id(this.uuidV7Generator.next())
                .robotId(robotId)
                .raidId(raidId)
                .source(CollectionSource.ROBOT_AUTO)
                .trashType(trashType)
                .count(count)
                .weightG(weightG)
                .location(location)
                .collectedAt(collectedAt)
                .build();

        final CollectionEvent saved = this.repository.save(event);
        log.info("로봇 수거 이벤트 저장 완료 — id={}, robotId={}, raidId={}", saved.getId(), robotId, raidId);
        return saved;
    }

    /**
     * 시민 신고 수거 이벤트를 저장한다.
     *
     * <p>{@code CITIZEN_REPORT} source로 저장되며, {@code userId} 는 필수이다.</p>
     *
     * @param userId      신고한 시민 사용자 ID (not null)
     * @param raidId      연관 레이드 ID. 레이드 외 수거 시 null 허용
     * @param trashType   수거된 쓰레기 유형 (not null)
     * @param count       수거 개수. null 이면 1 적용
     * @param weightG     수거 무게(그램). nullable
     * @param collectedAt 수거 발생 시각 UTC (not null)
     * @return 저장된 수거 이벤트
     * @throws NullPointerException     userId, trashType, collectedAt 중 하나가 null 인 경우
     * @throws IllegalArgumentException CITIZEN_REPORT 불변식 위반 시 (userId null 방어)
     * @since 2026-05-12
     */
    @Transactional
    public CollectionEvent recordCitizenReport(
            final UUID userId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final Integer weightG,
            final OffsetDateTime collectedAt) {
        return this.recordCitizenReport(userId, raidId, trashType, count, weightG, collectedAt, null, null);
    }

    /**
     * 시민 신고 수거 이벤트를 위치와 함께 저장한다.
     *
     * @param userId      신고한 시민 사용자 ID (not null)
     * @param raidId      연관 레이드 ID. 레이드 외 수거 시 null 허용
     * @param trashType   수거된 쓰레기 유형 (not null)
     * @param count       수거 개수. null 이면 1 적용
     * @param weightG     수거 무게(그램). nullable
     * @param collectedAt 수거 발생 시각 UTC (not null)
     * @param latitude    위도. longitude 와 함께 null 이거나 함께 값이 있어야 한다
     * @param longitude   경도. latitude 와 함께 null 이거나 함께 값이 있어야 한다
     * @return 저장된 수거 이벤트
     * @since 2026-05-12
     */
    @Transactional
    public CollectionEvent recordCitizenReport(
            final UUID userId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final Integer weightG,
            final OffsetDateTime collectedAt,
            final Double latitude,
            final Double longitude) {
        Objects.requireNonNull(userId, "userId는 null일 수 없습니다.");
        Objects.requireNonNull(trashType, "trashType은 null일 수 없습니다.");
        Objects.requireNonNull(collectedAt, "collectedAt은 null일 수 없습니다.");
        final Point location = buildLocation(latitude, longitude);

        final CollectionEvent event = CollectionEvent.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .raidId(raidId)
                .source(CollectionSource.CITIZEN_REPORT)
                .trashType(trashType)
                .count(count)
                .weightG(weightG)
                .location(location)
                .collectedAt(collectedAt)
                .build();

        final CollectionEvent saved = this.repository.save(event);
        log.info("시민 신고 수거 이벤트 저장 완료 — id={}, userId={}, raidId={}", saved.getId(), userId, raidId);
        return saved;
    }

    /**
     * 수거 이벤트 ID로 단건을 조회한다.
     *
     * @param eventId 수거 이벤트 ID (not null)
     * @return 수거 이벤트. 존재하지 않으면 {@link Optional#empty()}
     * @throws NullPointerException eventId 가 null 인 경우
     * @since 2026-05-12
     */
    public Optional<CollectionEvent> findById(final UUID eventId) {
        Objects.requireNonNull(eventId, "eventId는 null일 수 없습니다.");
        return this.repository.findById(eventId);
    }

    /**
     * 수거 시각 범위 내 총 수거 개수 합계를 반환한다.
     *
     * @param start 시작 시각 (inclusive, not null)
     * @param end   종료 시각 (exclusive, not null)
     * @return 총 수거 개수. 이벤트가 없으면 0
     * @throws NullPointerException start 또는 end 가 null 인 경우
     * @since 2026-05-12
     */
    public long sumCountByPeriod(final OffsetDateTime start, final OffsetDateTime end) {
        Objects.requireNonNull(start, "start는 null일 수 없습니다.");
        Objects.requireNonNull(end, "end는 null일 수 없습니다.");
        return this.repository.sumCountByCollectedAtBetween(start, end);
    }

    /**
     * 특정 레이드의 총 수거 개수 합계를 반환한다.
     *
     * @param raidId 레이드 ID (not null)
     * @return 총 수거 개수. 이벤트가 없으면 0
     * @throws NullPointerException raidId 가 null 인 경우
     * @since 2026-05-12
     */
    public long sumCountByRaidId(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId는 null일 수 없습니다.");
        return this.repository.sumCountByRaidId(raidId);
    }

    private static Point buildLocation(final Double latitude, final Double longitude) {
        if (latitude == null && longitude == null) {
            return null;
        }
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("latitude와 longitude는 함께 null이거나 함께 값이 있어야 합니다.");
        }
        if (!Double.isFinite(latitude)) {
            throw new IllegalArgumentException("latitude는 유한한 숫자여야 합니다. 실제값: " + latitude);
        }
        if (!Double.isFinite(longitude)) {
            throw new IllegalArgumentException("longitude는 유한한 숫자여야 합니다. 실제값: " + longitude);
        }
        if (latitude < -90.0 || latitude > 90.0) {
            throw new IllegalArgumentException("latitude는 -90 이상 90 이하여야 합니다. 실제값: " + latitude);
        }
        if (longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("longitude는 -180 이상 180 이하여야 합니다. 실제값: " + longitude);
        }
        final Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(longitude, latitude));
        point.setSRID(4326);
        return point;
    }
}
