package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.api.dto.CitizenRaidSort;
import kr.echoturtle.engagement.application.dto.HostQrSessionMetaResponse;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.application.event.RaidActivatedEvent;
import kr.echoturtle.engagement.application.event.RaidCancelledEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.application.event.RaidCreatedEvent;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 레이드 라이프사이클 서비스 — 생성/수정/취소/활성화/완료 및 상태 전이를 담당한다.
 *
 * <p>도메인 상태 전이 후 {@link EngagementEventPublisher}를 통해 Outbox 에 이벤트를 저장한다.
 * 이벤트 저장은 Service 메서드의 {@code @Transactional} 안에서 원자적으로 수행된다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidService {

    private static final List<ParticipationStatus> ACTIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED);

    private static final List<ParticipationStatus> COMPLETION_NOTIFY_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED);

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock systemClock;
    private final EngagementEventPublisher eventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final HostQrTokenGenerator hostQrTokenGenerator;
    private final ParticipationService participationService;

    /**
     * 호스트 QR 코드가 가리킬 프론트엔드 딥링크 base URL.
     *
     * <p>외부 카메라 앱(OS 카메라·Google Lens·카카오톡 QR)이 QR 코드를 스캔했을 때
     * 절대 URL 로 인식할 수 있도록, path-only 대신 이 base URL 을 접두어로 붙인다.</p>
     */
    @Value("${app.qr.frontend-base-url}")
    private String frontendBaseUrl;

    /**
     * 레이드 ID 로 단건을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 엔티티
     * @throws BusinessException 레이드를 찾을 수 없는 경우 (ENG_001)
     * @since 2026-05-11
     */
    public Raid findById(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
    }

    /**
     * COMPLETED 상태의 레이드를 유형 조건으로 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @param type   레이드 유형
     * @return COMPLETED 상태 레이드 엔티티
     * @throws BusinessException 레이드 미존재 또는 COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    public Raid findCompletedById(final UUID raidId, final RaidType type) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (raid.getStatus() != RaidStatus.COMPLETED || raid.getRaidType() != type) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        }
        return raid;
    }

    /**
     * 레이드 유형별 목록을 페이지 조회한다.
     *
     * @param type     레이드 유형
     * @param pageable 페이지 설정
     * @return 레이드 페이지
     * @since 2026-05-11
     */
    public Page<Raid> findByType(final RaidType type, final Pageable pageable) {
        Objects.requireNonNull(type, "type must not be null");
        return this.raidRepository.findByRaidType(type, pageable);
    }

    /**
     * 특정 생성자의 시민 레이드 목록을 페이지 조회한다.
     *
     * @param creatorId 생성자 ID
     * @param pageable  페이지 설정
     * @return 시민 레이드 페이지
     * @since 2026-05-11
     */
    public Page<Raid> findMyRaids(final UUID creatorId, final Pageable pageable) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        return this.raidRepository.findByCreatorIdAndRaidType(creatorId, RaidType.CITIZEN, pageable);
    }

    /**
     * 시민 레이드 위치 통계용 가시 레이드 목록과 메타 정보를 조회한다.
     *
     * <p>레이드 목록과 참여자 수 집계를 반환하며, 닉네임 조합은 Controller 계층에서
     * {@link RaidResponseFactory} 를 통해 수행한다.</p>
     *
     * @return 가시 시민 레이드 메타 정보 (목록 + 참여자 수 맵 + 기준 시각)
     * @since 2026-05-17
     */
    public CitizenRaidsMeta findCitizenRaidsMeta() {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final List<Raid> raids = this.findVisibleCitizenRaids(now);
        final Map<UUID, Long> counts = this.batchCount(raids);
        return new CitizenRaidsMeta(raids, counts, now);
    }

    /**
     * 시민 레이드 메타 정보.
     *
     * @param raids       가시 레이드 목록
     * @param countByRaid 레이드별 참여자 수 맵
     * @param now         조회 기준 시각
     */
    public record CitizenRaidsMeta(
            List<Raid> raids,
            Map<UUID, Long> countByRaid,
            OffsetDateTime now
    ) {}

    /**
     * 탐색 정렬 조건으로 시민 레이드 페이지를 조회한다.
     *
     * <p>정렬 및 페이지 분할은 in-memory 로 수행된다. 닉네임 조합은 Controller 계층에서
     * {@link RaidResponseFactory} 를 통해 수행한다.</p>
     *
     * @param sort     정렬 기준 (null 이면 LATEST)
     * @param lat      기준 위도 (DISTANCE 정렬 시)
     * @param lng      기준 경도 (DISTANCE 정렬 시)
     * @param pageable 페이지 설정
     * @return 정렬/페이지 분할된 레이드 페이지
     * @since 2026-05-17
     */
    public Page<Raid> exploreCitizenRaidsSorted(
            final CitizenRaidSort sort,
            final Double lat,
            final Double lng,
            final Pageable pageable) {
        Objects.requireNonNull(pageable, "pageable must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final List<Raid> raids = this.findVisibleCitizenRaids(now);
        final Map<UUID, Long> counts = this.batchCount(raids);
        final CitizenRaidSort resolvedSort = sort != null ? sort : CitizenRaidSort.LATEST;
        final Comparator<Raid> comparator = switch (resolvedSort) {
            case PARTICIPANTS -> Comparator
                    .<Raid, Long>comparing(raid -> counts.getOrDefault(raid.getId(), 0L))
                    .reversed()
                    .thenComparing(Raid::getScheduledAt);
            case DISTANCE -> lat != null && lng != null
                    ? Comparator
                    .comparingDouble((Raid raid) -> this.distanceKm(lat, lng, raid.getLocationLat(), raid.getLocationLng()))
                    .thenComparing(Raid::getScheduledAt)
                    : Comparator.comparing(Raid::getScheduledAt).reversed();
            case LATEST -> Comparator.comparing(Raid::getScheduledAt).reversed();
        };
        final List<Raid> sorted = raids.stream().sorted(comparator).toList();
        final int start = Math.min((int) pageable.getOffset(), sorted.size());
        final int end = Math.min(start + pageable.getPageSize(), sorted.size());
        return new PageImpl<>(sorted.subList(start, end), pageable, sorted.size());
    }

    /**
     * 시민 레이드를 생성한다 — host 자동 참여 없는 legacy 시그니처.
     *
     * <p>레이드만 생성하고 생성자(host)의 참여 row 는 적재하지 않는다. 기존 호출자(IT 등)
     * 호환을 위해 유지되며, 신규 호출은 host 자동 참여를 포함하는
     * {@link #createCitizenRaid(UUID, String, String, String, Double, Double, Integer, OffsetDateTime, OffsetDateTime, ActorState)}
     * overload 를 사용한다.</p>
     *
     * @param creatorId   생성자 ID
     * @param title       제목
     * @param description 설명
     * @param locationName 장소명
     * @param locationLat  위도
     * @param locationLng  경도
     * @param capacity    정원
     * @param scheduledAt 예정 일시
     * @param endAt       종료 일시
     * @return 생성된 레이드 엔티티 (host 자동 등록 없음)
     * @since 2026-05-11
     */
    @Transactional
    public Raid createCitizenRaid(
            final UUID creatorId,
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(scheduledAt, "scheduledAt must not be null");
        this.validateScheduleWindow(scheduledAt, endAt);

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.CITIZEN)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title(title)
                .description(description)
                .locationName(locationName)
                .locationLat(locationLat)
                .locationLng(locationLng)
                .capacity(capacity)
                .scheduledAt(scheduledAt)
                .endAt(endAt)
                .build();
        this.raidRepository.save(raid);
        this.eventPublisher.publish(new RaidCreatedEvent(
                raid.getId(), raid.getRaidType(), raid.getCreatorId(),
                raid.getScheduledAt(), raid.getEndAt(), OffsetDateTime.now(this.systemClock)));
        log.info("시민 레이드 생성 (host 자동 참여 없음) — raidId={}, creatorId={}", raid.getId(), creatorId);
        return raid;
    }

    /**
     * 시민 레이드를 생성하고 host 를 자동 참여자로 등록한다 — 표준 신규 경로.
     *
     * <p>controller 가 호출하는 표준 진입점. raid 저장 + {@link RaidCreatedEvent} 발행 +
     * {@link ParticipationService#apply}로 host 자동 참여 등록(actorState 명시)을
     * 단일 트랜잭션 안에서 원자적으로 수행한다.</p>
     *
     * @param creatorId   생성자 ID
     * @param title       제목
     * @param description 설명
     * @param locationName 장소명
     * @param locationLat  위도
     * @param locationLng  경도
     * @param capacity    정원
     * @param scheduledAt 예정 일시
     * @param endAt       종료 일시
     * @param actorState  생성자의 계정 상태 (BR-RAID-007 reward 판정 기준)
     * @return 생성된 레이드 엔티티 (host 가 APPLIED 상태로 자동 참여 등록됨)
     * @since 2026-05-20
     */
    @Transactional
    public Raid createCitizenRaid(
            final UUID creatorId,
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt,
            final ActorState actorState) {
        Objects.requireNonNull(actorState, "actorState must not be null");
        final Raid raid = this.createCitizenRaid(
                creatorId, title, description, locationName,
                locationLat, locationLng, capacity, scheduledAt, endAt);
        this.participationService.apply(raid.getId(), creatorId, actorState);
        log.info("host 자동 참여 등록 — raidId={}, creatorId={}, actorState={}",
                raid.getId(), creatorId, actorState);
        return raid;
    }

    /**
     * 공식 레이드를 생성한다 — ADMIN/SUPER_ADMIN 역할만 가능하다.
     *
     * @param creatorId   생성자 ID
     * @param title       제목
     * @param description 설명
     * @param locationName 장소명
     * @param locationLat  위도
     * @param locationLng  경도
     * @param capacity    정원
     * @param scheduledAt 예정 일시
     * @param endAt       종료 일시
     * @return 생성된 레이드 엔티티
     * @since 2026-05-11
     */
    @Transactional
    public Raid createOfficialRaid(
            final UUID creatorId,
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(scheduledAt, "scheduledAt must not be null");
        this.validateScheduleWindow(scheduledAt, endAt);

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title(title)
                .description(description)
                .locationName(locationName)
                .locationLat(locationLat)
                .locationLng(locationLng)
                .capacity(capacity)
                .scheduledAt(scheduledAt)
                .endAt(endAt)
                .build();
        this.raidRepository.save(raid);
        this.eventPublisher.publish(new RaidCreatedEvent(
                raid.getId(), raid.getRaidType(), raid.getCreatorId(),
                raid.getScheduledAt(), raid.getEndAt(), OffsetDateTime.now(this.systemClock)));
        log.info("공식 레이드 생성 — raidId={}, creatorId={}", raid.getId(), creatorId);
        return raid;
    }

    /**
     * 시민 레이드 정보를 수정한다.
     *
     * @param raidId       레이드 ID
     * @param requesterId  수정 요청자 ID (소유자 검증)
     * @param title        새 제목 (null 이면 변경 없음)
     * @param description  새 설명 (null 이면 변경 없음)
     * @param locationName 새 장소명 (null 이면 변경 없음)
     * @param locationLat  새 위도 (null 이면 변경 없음)
     * @param locationLng  새 경도 (null 이면 변경 없음)
     * @param capacity     새 정원 (null 이면 변경 없음)
     * @param scheduledAt  새 예정 일시 (null 이면 변경 없음)
     * @param endAt        새 종료 일시 (null 이면 변경 없음)
     * @return 수정된 레이드 엔티티
     * @throws BusinessException 레이드 미존재 (ENG_001) 또는 권한 없음 (ENG_003)
     * @since 2026-05-11
     */
    @Transactional
    public Raid updateCitizenRaid(
            final UUID raidId,
            final UUID requesterId,
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        this.validateScheduleWindow(scheduledAt, endAt);

        final Raid raid = this.requireOwnedRaid(raidId, requesterId);
        raid.updateCitizenInfo(title, description, locationName, locationLat, locationLng, capacity, scheduledAt, endAt);
        log.info("레이드 수정 — raidId={}, requesterId={}", raidId, requesterId);
        return raid;
    }

    /**
     * 레이드를 활성화하고 호스트 QR 세션 토큰을 발급한다 — SCHEDULED → ACTIVE 상태 전이.
     *
     * <p>상태 전이 성공 시 raw QR 토큰을 생성하여 1회 반환한다.
     * 이미 활성 QR 세션이 존재하면 {@link EngagementErrorCode#HOST_QR_SESSION_CONFLICT} 를 던진다.</p>
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @return 호스트 QR 세션 응답 (raw 토큰 1회 포함)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           활성화 시점 아님 (ENG_013), 상태 전이 불가 (ENG_017),
     *                           활성 QR 세션 충돌 (ENG_020)
     * @since 2026-05-17
     */
    @Transactional
    public HostQrSessionResponse activate(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaidForUpdate(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_EXPIRED);
        }
        if (!raid.canActivateAt(now)) {
            throw new BusinessException(EngagementErrorCode.ACTIVATION_NOT_READY);
        }
        if (raid.hasUsableActiveQrSessionAt(now)) {
            throw new BusinessException(EngagementErrorCode.HOST_QR_SESSION_CONFLICT);
        }
        try {
            raid.activate(now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_STATE_TRANSITION, e);
        }

        final String rawToken = this.hostQrTokenGenerator.generateRawToken();
        final String tokenHash = this.hostQrTokenGenerator.hashToken(rawToken);
        final OffsetDateTime expiresAt = now.plusMinutes(10);
        final String hostQrUrl = this.frontendBaseUrl + "/r/" + raidId + "/verify?token=" + rawToken;
        raid.issueActiveQrTokenHash(tokenHash, hostQrUrl, now, expiresAt);

        this.eventPublisher.publish(new RaidActivatedEvent(raid.getId(), raid.getRaidType(), now));
        log.info("레이드 활성화(신규 경로) — raidId={}, requesterId={}", raidId, requesterId);

        return new HostQrSessionResponse(rawToken, hostQrUrl, expiresAt.toInstant());
    }

    /**
     * 레이드를 활성화한다 — SCHEDULED → ACTIVE 상태 전이.
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @return 활성화된 레이드 엔티티
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003), 활성화 시점 아님 (ENG_013), 상태 전이 불가 (ENG_002)
     * @since 2026-05-11
     */
    @Transactional
    public Raid activateRaid(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaidForUpdate(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_EXPIRED);
        }
        if (!raid.canActivateAt(now)) {
            throw new BusinessException(EngagementErrorCode.ACTIVATION_NOT_READY);
        }
        try {
            raid.activate(now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }
        this.eventPublisher.publish(new RaidActivatedEvent(raid.getId(), raid.getRaidType(), now));
        log.info("레이드 활성화 — raidId={}, requesterId={}", raidId, requesterId);
        return raid;
    }

    /**
     * 레이드를 완료 처리한다 — ACTIVE → COMPLETED 상태 전이 (신규 표준 경로).
     *
     * <p>ACTIVE 상태가 아닌 경우 {@link EngagementErrorCode#INVALID_COMPLETION_REQUEST} 를 던진다.</p>
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003), 완료 불가 상태 (ENG_019)
     * @since 2026-05-17
     */
    @Transactional
    public void complete(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaidForUpdate(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        try {
            raid.complete(now);
            raid.clearActiveQrToken();
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_COMPLETION_REQUEST, e);
        }
        final List<UUID> participantUserIds = this.participationRepository
                .findByRaidIdAndStatusIn(raid.getId(), COMPLETION_NOTIFY_STATUSES)
                .stream()
                .map(EngagementParticipation::getUserId)
                .toList();
        final RaidCompletedEvent event = new RaidCompletedEvent(
                raid.getId(), raid.getRaidType(), now, participantUserIds);
        // Outbox 발행 — cross-service fan-out (user-service 알림 등)
        this.eventPublisher.publish(event);
        // Spring event 발행 — same-service 내부 정산 trigger
        //   (RewardSettlementService 가 AFTER_COMMIT 으로 수신하여 주최자 보너스 정산).
        //   common-archunit-rules 의 NoSelfConsume 정책상 same-service 내부 후속 처리는
        //   Kafka self-consume 대신 Spring event 채널을 사용한다.
        this.applicationEventPublisher.publishEvent(event);
        log.info("레이드 완료 처리(신규 경로) — raidId={}, requesterId={}, participantCount={}",
                raidId, requesterId, participantUserIds.size());
    }

    /**
     * 활성 호스트 QR 세션 메타 정보를 조회한다 — raw 토큰 미포함.
     *
     * <p>레이드가 ACTIVE 상태이고 유효한 QR 세션이 존재할 때만 메타 정보를 반환한다.
     * 활성 QR 세션이 없거나 만료된 경우 {@link EngagementErrorCode#HOST_QR_RELOAD_REQUIRED} 를 던진다.</p>
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @return 호스트 QR 세션 메타 응답 (URL + 만료 시각)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           활성 QR 세션 없음 (ENG_016)
     * @since 2026-05-17
     */
    public HostQrSessionMetaResponse getHostQrMeta(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaid(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (!raid.hasUsableActiveQrSessionAt(now)) {
            throw new BusinessException(EngagementErrorCode.HOST_QR_RELOAD_REQUIRED);
        }
        return new HostQrSessionMetaResponse(raid.getActiveQrUrl(), raid.getActiveQrExpiresAt().toInstant());
    }

    /**
     * 호스트 QR 토큰을 재발급한다 — 이전 hash 를 무효화하고 새 raw 토큰을 1회 반환한다.
     *
     * <p>레이드가 ACTIVE 상태일 때만 재발급이 가능하다. 재발급 시 기존 QR hash 는 즉시 무효화되어
     * 이전 토큰으로의 참여 인증이 차단된다.</p>
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @return 호스트 QR 세션 응답 (새 raw 토큰 1회 포함)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           ACTIVE 아닌 상태에서 재발급 시도 (ENG_020)
     * @since 2026-05-17
     */
    @Transactional
    public HostQrSessionResponse reissueHostQr(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaidForUpdate(raidId, requesterId);
        if (raid.getStatus() != RaidStatus.ACTIVE) {
            throw new BusinessException(EngagementErrorCode.HOST_QR_SESSION_CONFLICT);
        }
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final String rawToken = this.hostQrTokenGenerator.generateRawToken();
        final String tokenHash = this.hostQrTokenGenerator.hashToken(rawToken);
        final OffsetDateTime expiresAt = now.plusMinutes(10);
        final String hostQrUrl = this.frontendBaseUrl + "/r/" + raidId + "/verify?token=" + rawToken;
        raid.issueActiveQrTokenHash(tokenHash, hostQrUrl, now, expiresAt);

        log.info("호스트 QR 재발급 — raidId={}, requesterId={}", raidId, requesterId);
        return new HostQrSessionResponse(rawToken, hostQrUrl, expiresAt.toInstant());
    }

    /**
     * 레이드 취소를 요청한다 — SCHEDULED|ACTIVE → CANCELLED 상태 전이 (신규 표준 경로).
     *
     * <p>취소 불가 상태이면 {@link EngagementErrorCode#INVALID_CANCELLATION_REQUEST} 를 던진다.</p>
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           취소 마감 경과 (ENG_014), 취소 불가 상태 (ENG_018)
     * @since 2026-05-17
     */
    @Transactional
    public void requestCancellation(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaid(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (!raid.canCancelAt(now) && !raid.isDelayedAt(now)) {
            throw new BusinessException(EngagementErrorCode.CANCELLATION_DEADLINE_PASSED);
        }
        try {
            raid.cancel(now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_CANCELLATION_REQUEST, e);
        }
        final List<UUID> participantUserIds = this.participationRepository
                .findByRaidIdAndStatusIn(raid.getId(), COMPLETION_NOTIFY_STATUSES)
                .stream()
                .map(EngagementParticipation::getUserId)
                .toList();
        this.eventPublisher.publish(new RaidCancelledEvent(raid.getId(), raid.getRaidType(), now, participantUserIds));
        log.info("레이드 취소 요청(신규 경로) — raidId={}, requesterId={}, participantCount={}",
                raidId, requesterId, participantUserIds.size());
    }

    /**
     * 레이드를 취소한다 — SCHEDULED|ACTIVE → CANCELLED 상태 전이.
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003), 취소 마감 경과 (ENG_014)
     * @since 2026-05-11
     */
    @Transactional
    public void cancelRaid(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaid(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (!raid.canCancelAt(now) && !raid.isDelayedAt(now)) {
            throw new BusinessException(EngagementErrorCode.CANCELLATION_DEADLINE_PASSED);
        }
        try {
            raid.cancel(now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }
        final List<UUID> participantUserIds = this.participationRepository
                .findByRaidIdAndStatusIn(raid.getId(), COMPLETION_NOTIFY_STATUSES)
                .stream()
                .map(EngagementParticipation::getUserId)
                .toList();
        this.eventPublisher.publish(new RaidCancelledEvent(raid.getId(), raid.getRaidType(), now, participantUserIds));
        log.info("레이드 취소 — raidId={}, requesterId={}, participantCount={}",
                raidId, requesterId, participantUserIds.size());
    }

    /**
     * 레이드를 완료 처리한다 — ACTIVE → COMPLETED 상태 전이.
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID (소유자 검증)
     * @throws BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003), 상태 전이 불가 (ENG_002)
     * @since 2026-05-11
     */
    @Transactional
    public void completeRaid(final UUID raidId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final Raid raid = this.requireOwnedRaidForUpdate(raidId, requesterId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        try {
            raid.complete(now);
            raid.clearActiveQrToken();
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }
        final List<UUID> participantUserIds = this.participationRepository
                .findByRaidIdAndStatusIn(raid.getId(), COMPLETION_NOTIFY_STATUSES)
                .stream()
                .map(EngagementParticipation::getUserId)
                .toList();
        final RaidCompletedEvent event = new RaidCompletedEvent(
                raid.getId(), raid.getRaidType(), now, participantUserIds);
        this.eventPublisher.publish(event);
        this.applicationEventPublisher.publishEvent(event);
        log.info("레이드 완료 처리 — raidId={}, requesterId={}, participantCount={}",
                raidId, requesterId, participantUserIds.size());
    }

    /**
     * 레이드의 활성 참여자 수를 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 활성 참여자 수
     * @since 2026-05-11
     */
    public long countActiveParticipants(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.participationRepository.countByRaidIdAndStatusIn(raidId, ACTIVE_STATUSES);
    }

    private Map<UUID, Long> batchCount(final List<Raid> raids) {
        if (raids.isEmpty()) {
            return Map.of();
        }
        final List<UUID> raidIds = raids.stream()
                .map(Raid::getId)
                .toList();
        final List<Object[]> rows = this.participationRepository.countGroupByRaidId(raidIds, ACTIVE_STATUSES);
        final Map<UUID, Long> result = new HashMap<>(rows.size());
        for (final Object[] row : rows) {
            result.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }

    private List<Raid> findVisibleCitizenRaids(final OffsetDateTime now) {
        return this.raidRepository.findVisibleByRaidTypeAndStatusIn(
                RaidType.CITIZEN,
                List.of(RaidStatus.ACTIVE, RaidStatus.SCHEDULED),
                now);
    }

    private double distanceKm(final double lat, final double lng, final Double targetLat, final Double targetLng) {
        if (targetLat == null || targetLng == null || targetLat == 0 || targetLng == 0) {
            return Double.POSITIVE_INFINITY;
        }
        final double earthRadiusKm = 6371.0;
        final double dLat = Math.toRadians(targetLat - lat);
        final double dLng = Math.toRadians(targetLng - lng);
        final double lat1 = Math.toRadians(lat);
        final double lat2 = Math.toRadians(targetLat);
        final double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private Raid requireOwnedRaid(final UUID raidId, final UUID requesterId) {
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!requesterId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        return raid;
    }

    private Raid requireOwnedRaidForUpdate(final UUID raidId, final UUID requesterId) {
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!requesterId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        return raid;
    }

    private void validateScheduleWindow(final OffsetDateTime scheduledAt, final OffsetDateTime endAt) {
        if (scheduledAt != null && endAt != null && !endAt.isAfter(scheduledAt)) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE);
        }
    }
}
