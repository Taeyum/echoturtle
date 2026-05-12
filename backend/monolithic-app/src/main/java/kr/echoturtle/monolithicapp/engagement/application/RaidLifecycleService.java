package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.port.UserNicknameLookupPort;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CreateRaidRequest;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRaidLocationStatsResponse;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRaidSort;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.dto.UpdateRaidRequest;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.event.RaidActivatedEvent;
import kr.echoturtle.monolithicapp.engagement.event.RaidCancelledEvent;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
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
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 레이드 라이프사이클 서비스 — 생성/수정/취소/활성화/완료 및 상태 전이를 담당한다.
 *
 * <p>알림 발행은 ADR-986 패턴에 따라 AFTER_COMMIT 이벤트({@link RaidActivatedEvent},
 * {@link RaidCancelledEvent}, {@link RaidCompletedEvent})로 분리한다.
 * 알림 실패가 상태 전이 트랜잭션을 롤백시키지 않는다.</p>
 *
 * <p>페이지 목록 조회 시 참여자 수를 단건 반복 조회하던 N+1 문제를 배치 조회로 전환하였다.
 * {@link ParticipationRepository#countGroupByRaidId}를 통해 페이지 내 모든 레이드의 참여자 수를
 * 한 번의 GROUP BY 쿼리로 가져온다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidLifecycleService {

    private static final List<ParticipationStatus> ACTIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED);

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final UuidV7Generator uuidV7Generator;
    private final ApplicationEventPublisher events;
    private final UserService userService;
    private final UserNicknameLookupPort userNicknameLookupPort;
    private final QrTokenHasher qrTokenHasher;
    private final Clock systemClock;
    private final RaidAuthorization raidAuthorization;

    @Value("${qr.session.ttl-minutes:30}")
    private long qrSessionTtlMinutes;

    @Value("${qr.session.host-qr-meta-response-enabled:false}")
    private boolean hostQrMetaResponseEnabled;

    /**
     * 레이드 ID로 단건을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 응답 DTO (현재 참여자 수 및 만료 여부 포함)
     * @throws BusinessException 레이드를 찾을 수 없는 경우 (ENG_001), 만료된 레이드인 경우 (ENG_015)
     * @since 2026-04-23
     */
    public RaidResponse findById(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_EXPIRED);
        }
        final long count = this.singleCount(raidId);
        return RaidResponse.from(raid, (int) count, this.resolveNickname(raid.getCreatorId()), now);
    }

    /**
     * COMPLETED 상태의 레이드를 단건 조회한다 — 레이드 기록 단건 조회용.
     *
     * <p>"COMPLETED 상태만 반환" 명세를 컨트롤러 진입 시점에 보장한다.
     * 레이드가 존재하더라도 COMPLETED 상태가 아니면 {@code RAID_NOT_FOUND(ENG_001)}을 던진다.</p>
     *
     * @param raidId 레이드 ID
     * @param type   레이드 유형 (유형 불일치 시 RAID_NOT_FOUND)
     * @return COMPLETED 상태 레이드 응답 DTO
     * @throws BusinessException 레이드 미존재(ENG_001), COMPLETED 아닌 상태(ENG_001), 유형 불일치(ENG_001)
     * @since 2026-04-23
     */
    public CitizenRecordDetailResponse findCompletedById(final UUID raidId, final RaidType type) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (raid.getStatus() != RaidStatus.COMPLETED || raid.getRaidType() != type) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        }
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final long count = this.singleCount(raidId);
        final List<Participation> participations = this.participationRepository.findByRaidIdAndStatusIn(raidId, ACTIVE_STATUSES);
        final Map<UUID, UserResponse> usersById = this.userService.findByIdIn(
                participations.stream().map(Participation::getUserId).toList()
        );
        final List<CitizenRecordDetailResponse.ParticipantItem> participants = participations.stream()
                .map(participation -> CitizenRecordDetailResponse.ParticipantItem.from(
                        participation,
                        usersById.get(participation.getUserId())
                ))
                .toList();
        return CitizenRecordDetailResponse.from(
                raid,
                (int) count,
                this.resolveNickname(raid.getCreatorId()),
                now,
                participants
        );
    }

    /**
     * 레이드 유형별 목록을 페이지 조회한다.
     *
     * <p>배치 참여자 수 조회({@link ParticipationRepository#countGroupByRaidId})로 N+1을 방지한다.</p>
     *
     * @param type     레이드 유형
     * @param pageable 페이지 설정
     * @return 레이드 페이지 응답
     * @since 2026-04-23
     */
    public PageResponse<RaidResponse> findByType(final RaidType type, final Pageable pageable) {
        Objects.requireNonNull(type, "type must not be null");
        final Page<Raid> page = this.raidRepository.findByRaidType(type, pageable);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now));
    }

    /**
     * COMPLETED 상태 레이드를 유형별로 페이지 조회한다 — 레이드 기록 조회용.
     *
     * <p>배치 참여자 수 조회로 N+1을 방지한다.</p>
     *
     * @param type     레이드 유형
     * @param pageable 페이지 설정
     * @return 완료된 레이드 페이지 응답
     * @since 2026-04-23
     */
    public PageResponse<RaidResponse> findCompletedByType(final RaidType type, final Pageable pageable) {
        Objects.requireNonNull(type, "type must not be null");
        final Page<Raid> page = this.raidRepository.findByRaidTypeAndStatus(type, RaidStatus.COMPLETED, pageable);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now));
    }

    /**
     * 특정 생성자의 시민 레이드 목록을 페이지 조회한다 — "내가 만든 레이드" 조회용.
     *
     * <p>배치 참여자 수 조회로 N+1을 방지한다.</p>
     *
     * @param creatorId 생성자 ID
     * @param pageable  페이지 설정
     * @return 시민 레이드 페이지 응답
     * @since 2026-04-23
     */
    public PageResponse<RaidResponse> findMyRaids(final UUID creatorId, final Pageable pageable) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        final Page<Raid> page = this.raidRepository.findByCreatorIdAndRaidType(creatorId, RaidType.CITIZEN, pageable);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now));
    }

    public CitizenRaidLocationStatsResponse findCitizenLocationStats() {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final List<Raid> raids = this.findVisibleCitizenRaids(now);
        final Map<UUID, Long> counts = this.batchCount(raids);
        final Map<UUID, String> nicknames = this.resolveNicknames(raids);
        final List<RaidResponse> responses = raids.stream()
                .map(r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now))
                .toList();
        final List<RaidResponse> hotRaids = responses.stream()
                .sorted(Comparator.comparing(RaidResponse::currentParticipants).reversed()
                        .thenComparing(RaidResponse::scheduledAt))
                .limit(2)
                .toList();
        final int activeCount = (int) responses.stream().filter(r -> r.status() == RaidStatus.ACTIVE).count();
        final int scheduledCount = (int) responses.stream().filter(r -> r.status() == RaidStatus.SCHEDULED).count();
        return new CitizenRaidLocationStatsResponse(responses.size(), activeCount, scheduledCount, responses, hotRaids);
    }

    public PageResponse<RaidResponse> exploreCitizenRaids(
            final CitizenRaidSort sort,
            final Double lat,
            final Double lng,
            final Pageable pageable) {
        Objects.requireNonNull(pageable, "pageable must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final List<Raid> raids = this.findVisibleCitizenRaids(now);
        final Map<UUID, Long> counts = this.batchCount(raids);
        final Map<UUID, String> nicknames = this.resolveNicknames(raids);
        final CitizenRaidSort resolvedSort = sort != null ? sort : CitizenRaidSort.LATEST;
        final Comparator<Raid> comparator = switch (resolvedSort) {
            case PARTICIPANTS -> Comparator
                    .<Raid, Long>comparing(r -> counts.getOrDefault(r.getId(), 0L))
                    .reversed()
                    .thenComparing(Raid::getScheduledAt);
            case DISTANCE -> lat != null && lng != null
                    ? Comparator
                            .comparingDouble((Raid r) -> this.distanceKm(lat, lng, r.getLocationLat(), r.getLocationLng()))
                            .thenComparing(Raid::getScheduledAt)
                    : Comparator.comparing(Raid::getScheduledAt).reversed();
            case LATEST -> Comparator.comparing(Raid::getScheduledAt).reversed();
        };
        final List<Raid> sorted = raids.stream().sorted(comparator).toList();
        final int start = Math.min((int) pageable.getOffset(), sorted.size());
        final int end = Math.min(start + pageable.getPageSize(), sorted.size());
        final Page<Raid> page = new PageImpl<>(sorted.subList(start, end), pageable, sorted.size());
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId()), now));
    }

    /**
     * 호스트가 현재 활성 QR 세션 메타데이터를 조회한다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.
     * raid 미존재 → 404, 정책 위반 → 403 으로 자연 분리된다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @return host QR 세션 메타데이터 응답
     * @throws BusinessException 미존재(ENG_001), 권한 없음(ENG_003),
     *                            QR 세션 없음(ENG_016)
     * @since 2026-04-30
     */
    public HostQrSessionMetaResponse getHostQrSession(final UUID raidId, final RaidActor actor) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        final Raid raid = this.requireManagedRaid(raidId, actor);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.getStatus() != RaidStatus.ACTIVE) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_ACTIVE_FOR_QR);
        }
        if (!raid.hasUsableActiveQrSessionAt(now) || !this.hostQrMetaResponseEnabled) {
            throw new BusinessException(EngagementErrorCode.HOST_QR_RELOAD_REQUIRED);
        }
        return this.toHostQrSessionMetaResponse(raid);
    }

    /**
     * 시민 레이드를 생성한다.
     *
     * @param creatorId 생성자 ID (SecurityContext에서 추출)
     * @param req       생성 요청 DTO
     * @return 생성된 레이드 응답 DTO
     * @since 2026-04-23
     */
    @Transactional
    public RaidResponse createCitizenRaid(final UUID creatorId, final CreateRaidRequest req) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Objects.requireNonNull(req, "req must not be null");
        validateScheduleWindow(req.scheduledAt(), req.endAt());

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.CITIZEN)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title(req.title())
                .description(req.description())
                .locationName(req.locationName())
                .locationLat(req.locationLat())
                .locationLng(req.locationLng())
                .capacity(req.capacity())
                .scheduledAt(req.scheduledAt())
                .endAt(req.endAt())
                .build();
        this.raidRepository.save(raid);
        log.info("시민 레이드 생성 — raidId={}, creatorId={}", raid.getId(), creatorId);
        return RaidResponse.from(raid, 0, this.resolveNickname(creatorId), OffsetDateTime.now(this.systemClock));
    }

    /**
     * 공식 레이드를 생성한다 — ADMIN/SUPER_ADMIN 역할만 가능하다.
     *
     * @param creatorId 생성자 ID (SecurityContext에서 추출)
     * @param req       생성 요청 DTO
     * @return 생성된 레이드 응답 DTO
     * @since 2026-04-28
     */
    @Transactional
    public RaidResponse createOfficialRaid(final UUID creatorId, final CreateRaidRequest req) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Objects.requireNonNull(req, "req must not be null");
        validateScheduleWindow(req.scheduledAt(), req.endAt());

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title(req.title())
                .description(req.description())
                .locationName(req.locationName())
                .locationLat(req.locationLat())
                .locationLng(req.locationLng())
                .capacity(req.capacity())
                .scheduledAt(req.scheduledAt())
                .endAt(req.endAt())
                .build();
        this.raidRepository.save(raid);
        log.info("공식 레이드 생성 — raidId={}, creatorId={}", raid.getId(), creatorId);
        return RaidResponse.from(raid, 0, this.resolveNickname(creatorId), OffsetDateTime.now(this.systemClock));
    }

    /**
     * 시민 레이드 정보를 수정한다 — creator 본인만 가능하다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.
     * CITIZEN 레이드 유형 제약은 권한 검증 통과 후 도메인 의미로 추가 확인한다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @param req    수정 요청 DTO (null 필드는 변경 없음)
     * @return 수정된 레이드 응답 DTO
     * @throws BusinessException 레이드 미존재 (ENG_001) 또는 권한 없음 (ENG_003)
     * @since 2026-04-23
     */
    @Transactional
    public RaidResponse updateRaid(final UUID raidId, final RaidActor actor, final UpdateRaidRequest req) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(req, "req must not be null");

        final Raid raid = this.requireManagedRaid(raidId, actor);
        validateScheduleWindow(req.scheduledAt(), req.endAt());
        raid.updateCitizenInfo(
                req.title(), req.description(), req.locationName(),
                req.locationLat(), req.locationLng(), req.capacity(), req.scheduledAt(), req.endAt());
        log.info("레이드 수정 — raidId={}, actorId={}, raidType={}", raidId, actor.userId(), raid.getRaidType());
        final long count = this.singleCount(raidId);
        return RaidResponse.from(raid, (int) count, this.resolveNickname(raid.getCreatorId()), OffsetDateTime.now(this.systemClock));
    }

    /**
     * 호스트가 cleanup 을 시작하고 첫 active QR 토큰을 발급한다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @return 발급된 active QR 세션 응답 (raw token 포함)
     * @throws BusinessException 미존재(ENG_001), 권한 없음(ENG_003),
     *                            활성화 시점 아님(ENG_013), 상태 전이 불가(ENG_002)
     * @since 2026-04-30
     */
    @Transactional
    public HostQrSessionResponse activateRaid(final UUID raidId, final RaidActor actor) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actor);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_EXPIRED);
        }
        if (!raid.canActivateAt(now)) {
            throw new BusinessException(EngagementErrorCode.ACTIVATION_NOT_READY);
        }
        final String rawToken = this.qrTokenHasher.generateRawToken();
        final OffsetDateTime expiresAt = now.plusMinutes(this.qrSessionTtlMinutes);
        try {
            raid.activate(now);
            raid.issueActiveQrTokenHash(this.qrTokenHasher.hash(rawToken), now, expiresAt);
        } catch (IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }
        final List<Participation> appliedParticipants = this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED)
        );
        final List<UUID> registeredUserIds = appliedParticipants.stream()
                .filter(p -> p.getActorStateAtCreation() == ActorState.REGISTERED)
                .map(Participation::getUserId)
                .toList();
        this.events.publishEvent(new RaidActivatedEvent(raidId, now, registeredUserIds));

        log.info("raid activated: raidId={}, actorId={}, notificationTargets={}",
                raidId, actor.userId(), registeredUserIds.size());
        return this.toHostQrSessionResponse(raid, rawToken);
    }

    /**
     * 호스트가 진행 중 cleanup 의 QR 토큰을 재발급한다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @return 재발급된 active QR 세션 응답 (raw token 포함)
     * @throws BusinessException 미존재(ENG_001), 권한 없음(ENG_003), ACTIVE 상태 아님(ENG_009)
     * @since 2026-04-30
     */
    @Transactional
    public HostQrSessionResponse reissueActiveQrToken(final UUID raidId, final RaidActor actor) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actor);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final String rawToken = this.qrTokenHasher.generateRawToken();
        final OffsetDateTime expiresAt = now.plusMinutes(this.qrSessionTtlMinutes);
        try {
            raid.issueActiveQrTokenHash(this.qrTokenHasher.hash(rawToken), now, expiresAt);
        } catch (IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_ACTIVE_FOR_QR, e);
        }
        return this.toHostQrSessionResponse(raid, rawToken);
    }

    /**
     * 레이드를 취소한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.
     * 컨트롤러 {@code @PreAuthorize}는 인증 + Guest 차단까지만 책임지고, raid type 별
     * 정책은 본 service 가 helper 빈으로 위임한다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @throws BusinessException 미존재(ENG_001), 권한 없음(ENG_003),
     *                            취소 마감 경과(ENG_014)
     * @since 2026-04-30
     */
    @Transactional
    public void cancelRaid(final UUID raidId, final RaidActor actor) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        final Raid raid = this.requireManagedRaid(raidId, actor);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (!raid.canCancelAt(now) && !raid.isDelayedAt(now)) {
            throw new BusinessException(EngagementErrorCode.CANCELLATION_DEADLINE_PASSED);
        }
        try {
            raid.cancel(now);
        } catch (IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }
        final List<Participation> participantsToNotify = this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED)
        );
        final List<UUID> participantUserIds = participantsToNotify.stream()
                .map(Participation::getUserId)
                .toList();
        this.events.publishEvent(new RaidCancelledEvent(raidId, now, participantUserIds));
        log.info("레이드 취소 — raidId={}, actorId={}, notificationTargets={}", raidId, actor.userId(), participantUserIds.size());
    }

    /**
     * 레이드를 완료 처리하고 {@link RaidCompletedEvent}를 발행한다.
     *
     * <p>권한 검증은 {@link RaidAuthorization}이 정책 단일 진입점으로 평가한다.
     * 알림 생성은 현재 트랜잭션 안에서 수행되므로 트랜잭션 rollback 시 알림 row 도 함께 rollback 된다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @throws BusinessException 미존재(ENG_001), 권한 없음(ENG_003), 상태 전이 불가(ENG_002)
     * @since 2026-04-30
     */
    @Transactional
    public void completeRaid(final UUID raidId, final RaidActor actor) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actor);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        try {
            raid.complete(now);
            raid.clearActiveQrToken();
        } catch (IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }

        final List<Participation> verifiedParticipants = this.participationRepository
                .findByRaidIdAndStatusAndActorStateAtCreation(raidId, ParticipationStatus.VERIFIED, ActorState.REGISTERED);
        final List<UUID> verifiedParticipantUserIds = verifiedParticipants.stream()
                .map(Participation::getUserId)
                .toList();
        this.events.publishEvent(new RaidCompletedEvent(raidId, now, verifiedParticipantUserIds));
        log.info("레이드 완료 처리 — raidId={}, actorId={}, 알림 대상자={}",
                raidId, actor.userId(), verifiedParticipantUserIds.size());
    }

    /**
     * 페이지 결과에 포함된 레이드들의 참여자 수를 배치 조회하여 Map으로 반환한다.
     *
     * <p>단건 반복 조회(N+1) 대신 단일 GROUP BY 쿼리로 처리한다.</p>
     *
     * @param page 레이드 페이지
     * @return raidId → 참여자 수 Map
     * @since 2026-04-23
     */
    private Map<UUID, Long> batchCount(final Page<Raid> page) {
        if (page.isEmpty()) {
            return Map.of();
        }
        final List<UUID> raidIds = page.getContent().stream()
                .map(Raid::getId)
                .toList();
        final List<Object[]> rows = this.participationRepository.countGroupByRaidId(raidIds, ACTIVE_STATUSES);
        final Map<UUID, Long> result = new HashMap<>(rows.size());
        for (final Object[] row : rows) {
            result.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return result;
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

    /**
     * 단건 레이드의 현재 활성 참여자 수를 조회한다.
     *
     * <p>단건 조회(findById, updateCitizenRaid)에서는 배치가 불필요하므로 단건 count를 사용한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 활성 참여자 수
     * @since 2026-04-23
     */
    private long singleCount(final UUID raidId) {
        return this.participationRepository.countByRaidIdAndStatusIn(raidId, ACTIVE_STATUSES);
    }

    /**
     * 호스트 관리 행위를 위한 raid 를 조회하고 권한을 검증한다 (read-only).
     *
     * <p>raid 미존재 → {@code RAID_NOT_FOUND}(404), 정책 위반 → {@code FORBIDDEN}(403).
     * OFFICIAL 레이드의 RAID_MANAGER 분기는 {@link RaidAuthorization}이 캡슐화한다.</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @return 권한 검증을 통과한 레이드
     * @throws BusinessException 미존재(ENG_001) / 권한 없음(ENG_003)
     * @since 2026-04-30
     */
    private Raid requireManagedRaid(final UUID raidId, final RaidActor actor) {
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        this.raidAuthorization.requireManage(raid, actor);
        return raid;
    }

    /**
     * 호스트 관리 행위를 위한 raid 를 비관락(FOR UPDATE)으로 조회하고 권한을 검증한다.
     *
     * <p>lock 획득 순서는 ID 오름차순(deadlock 방지).
     * raid 미존재 → {@code RAID_NOT_FOUND}(404), 정책 위반 → {@code FORBIDDEN}(403).</p>
     *
     * @param raidId 레이드 ID
     * @param actor  controller adapter 에서 변환한 RaidActor
     * @return 권한 검증을 통과한 레이드 (FOR UPDATE 락 획득 상태)
     * @throws BusinessException 미존재(ENG_001) / 권한 없음(ENG_003)
     * @since 2026-04-30
     */
    private Raid requireManagedRaidForUpdate(final UUID raidId, final RaidActor actor) {
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        this.raidAuthorization.requireManage(raid, actor);
        return raid;
    }

    private HostQrSessionResponse toHostQrSessionResponse(final Raid raid, final String rawToken) {
        return new HostQrSessionResponse(
                raid.getId(),
                raid.getStatus().name(),
                rawToken,
                raid.getActiveQrIssuedAt(),
                raid.getActiveQrExpiresAt()
        );
    }

    private HostQrSessionMetaResponse toHostQrSessionMetaResponse(final Raid raid) {
        return new HostQrSessionMetaResponse(
                raid.getId(),
                raid.getStatus().name(),
                raid.getActiveQrIssuedAt(),
                raid.getActiveQrExpiresAt()
        );
    }

    private void validateScheduleWindow(final OffsetDateTime scheduledAt, final OffsetDateTime endAt) {
        if (scheduledAt != null && endAt != null && !endAt.isAfter(scheduledAt)) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE);
        }
    }

    /** 단건 레이드의 creator 닉네임을 조회한다. */
    private String resolveNickname(final UUID creatorId) {
        if (creatorId == null) return null;
        return this.userNicknameLookupPort.findNicknamesByUserIds(List.of(creatorId)).get(creatorId);
    }

    /** 페이지 내 모든 레이드의 creator 닉네임을 배치 조회한다. */
    private Map<UUID, String> resolveNicknames(final Page<Raid> page) {
        if (page.isEmpty()) return Map.of();
        final Collection<UUID> creatorIds = page.getContent().stream()
                .map(Raid::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return this.userNicknameLookupPort.findNicknamesByUserIds(creatorIds);
    }

    private Map<UUID, String> resolveNicknames(final List<Raid> raids) {
        if (raids.isEmpty()) return Map.of();
        final Collection<UUID> creatorIds = raids.stream()
                .map(Raid::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return this.userNicknameLookupPort.findNicknamesByUserIds(creatorIds);
    }

    private List<Raid> findVisibleCitizenRaids(final OffsetDateTime now) {
        return this.raidRepository.findVisibleByRaidTypeAndStatusIn(
                RaidType.CITIZEN,
                List.of(RaidStatus.ACTIVE, RaidStatus.SCHEDULED),
                now
        );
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
}
