package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.dto.CreateRaidRequest;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.dto.UpdateRaidRequest;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 레이드 라이프사이클 서비스 — 생성/수정/취소/완료 및 상태 전이를 담당한다.
 *
 * <p>{@link RaidCompletedEvent}는 {@code AFTER_COMMIT} 단계에서 {@code RewardSettlementListener}를 트리거한다.</p>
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
    private final NotificationProducerPort notificationProducerPort;
    private final RaidAutoCompletionService raidAutoCompletionService;
    private final UserService userService;
    private final QrTokenHasher qrTokenHasher;
    private final Clock systemClock;

    @Value("${qr.session.ttl-minutes:30}")
    private long qrSessionTtlMinutes;

    @Value("${qr.session.host-qr-meta-response-enabled:false}")
    private boolean hostQrMetaResponseEnabled;

    /**
     * 레이드 ID로 단건을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 응답 DTO (현재 참여자 수 포함)
     * @throws BusinessException 레이드를 찾을 수 없는 경우 (ENG_001)
     * @since 2026-04-23
     */
    @Transactional
    public RaidResponse findById(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        this.raidAutoCompletionService.completeExpiredActiveRaid(raidId);
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (raid.isExpiredAt(OffsetDateTime.now())) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        }
        final long count = this.singleCount(raidId);
        return RaidResponse.from(raid, (int) count, this.resolveNickname(raid.getCreatorId()));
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
    @Transactional
    public PageResponse<RaidResponse> findByType(final RaidType type, final Pageable pageable) {
        Objects.requireNonNull(type, "type must not be null");
        Page<Raid> page = this.raidRepository.findByRaidType(type, pageable);
        page.getContent().stream()
                .map(Raid::getId)
                .forEach(this.raidAutoCompletionService::completeExpiredActiveRaid);
        page = this.raidRepository.findByRaidType(type, pageable);
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId())));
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
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId())));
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
    @Transactional
    public PageResponse<RaidResponse> findMyRaids(final UUID creatorId, final Pageable pageable) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Page<Raid> page = this.raidRepository.findByCreatorIdAndRaidType(creatorId, RaidType.CITIZEN, pageable);
        page.getContent().stream()
                .map(Raid::getId)
                .forEach(this.raidAutoCompletionService::completeExpiredActiveRaid);
        page = this.raidRepository.findByCreatorIdAndRaidType(creatorId, RaidType.CITIZEN, pageable);
        final Map<UUID, Long> counts = this.batchCount(page);
        final Map<UUID, String> nicknames = this.resolveNicknames(page);
        return PageResponse.of(page, r -> RaidResponse.from(r, counts.getOrDefault(r.getId(), 0L).intValue(), nicknames.get(r.getCreatorId())));
    }

    /**
     * Host가 현재 활성 QR 세션을 조회한다.
     *
     * @param raidId  raid id
     * @param actorId host user id
     * @return host QR session response
     * @since 2026-04-29
     */
    @Transactional
    public HostQrSessionMetaResponse getHostQrSession(final UUID raidId, final UUID actorId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        this.raidAutoCompletionService.completeExpiredActiveRaid(raidId);
        final Raid raid = this.requireManagedRaid(raidId, actorId);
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
        return RaidResponse.from(raid, 0, this.resolveNickname(creatorId));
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
        return RaidResponse.from(raid, 0, this.resolveNickname(creatorId));
    }

    /**
     * 시민 레이드 정보를 수정한다 — creator 본인만 가능하다.
     *
     * @param raidId  레이드 ID
     * @param actorId 수정 요청자 ID
     * @param req     수정 요청 DTO (null 필드는 변경 없음)
     * @return 수정된 레이드 응답 DTO
     * @throws BusinessException 레이드 미존재 (ENG_001) 또는 권한 없음 (ENG_003)
     * @since 2026-04-23
     */
    @Transactional
    public RaidResponse updateCitizenRaid(final UUID raidId, final UUID actorId, final UpdateRaidRequest req) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(req, "req must not be null");

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!actorId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        if (raid.getRaidType() != RaidType.CITIZEN) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        validateScheduleWindow(req.scheduledAt(), req.endAt());
        raid.updateCitizenInfo(
                req.title(), req.description(), req.locationName(),
                req.locationLat(), req.locationLng(), req.capacity(), req.scheduledAt(), req.endAt());
        log.info("시민 레이드 수정 — raidId={}, actorId={}", raidId, actorId);
        final long count = this.singleCount(raidId);
        return RaidResponse.from(raid, (int) count, this.resolveNickname(raid.getCreatorId()));
    }

    /**
     * Host가 cleanup을 시작하고 첫 QR 토큰을 발급한다.
     *
     * @param raidId  raid id
     * @param actorId host user id
     * @return active QR session response
     * @since 2026-04-29
     */
    @Transactional
    public HostQrSessionResponse activateRaid(final UUID raidId, final UUID actorId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actorId);
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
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
        int notifiedParticipants = 0;
        for (final Participation participation : appliedParticipants) {
            if (participation.getActorStateAtCreation() != ActorState.REGISTERED) {
                continue;
            }
            this.notificationProducerPort.createRaidStart(raidId, participation.getUserId());
            notifiedParticipants++;
        }

        log.info("raid activated and start notifications created: raidId={}, actorId={}, notifiedParticipants={}",
                raidId, actorId, notifiedParticipants);
        return this.toHostQrSessionResponse(raid, rawToken);
    }

    /**
     * Host가 진행 중 cleanup의 QR 토큰을 재발급한다.
     *
     * @param raidId  raid id
     * @param actorId host user id
     * @return refreshed QR session response
     * @since 2026-04-29
     */
    @Transactional
    public HostQrSessionResponse reissueActiveQrToken(final UUID raidId, final UUID actorId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actorId);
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
     * 레이드를 취소한다.
     *
     * <p>CITIZEN 레이드는 creator 본인만 취소할 수 있다.
     * OFFICIAL 레이드의 권한 검증은 Controller 레이어의 {@code @PreAuthorize}에서 수행한다.</p>
     *
     * @param raidId  레이드 ID
     * @param actorId 취소 요청자 ID
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003), 상태 전이 불가 (ENG_002)
     * @since 2026-04-23
     */
    @Transactional
    public void cancelRaid(final UUID raidId, final UUID actorId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!actorId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        final OffsetDateTime now = OffsetDateTime.now();
        if (!raid.canCancelAt(now)) {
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
        for (final Participation participation : participantsToNotify) {
            this.notificationProducerPort.createRaidCancelled(raidId, participation.getUserId());
        }
        log.info("레이드 취소 — raidId={}, actorId={}", raidId, actorId);
    }

    /**
     * 레이드를 완료 처리하고 {@link RaidCompletedEvent}를 발행한다.
     *
     * <p>레이드 종료 시점에 검증 참여자에게 알림을 보낸다.
     * 알림 생성은 현재 트랜잭션 안에서 수행되므로 트랜잭션 rollback 시 알림 row도 함께 rollback된다.</p>
     *
     * @param raidId  레이드 ID
     * @param actorId 완료 요청자 ID
     * @throws BusinessException 레이드 미존재 (ENG_001) 또는 상태 전이 불가 (ENG_002)
     * @since 2026-04-23
     */
    @Transactional
    public void completeRaid(final UUID raidId, final UUID actorId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        final Raid raid = this.requireManagedRaidForUpdate(raidId, actorId);
        final OffsetDateTime now = OffsetDateTime.now();
        try {
            raid.complete(now);
            raid.clearActiveQrToken();
        } catch (IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE, e);
        }

        final List<Participation> verifiedParticipants = this.participationRepository
                .findByRaidIdAndStatusAndActorStateAtCreation(raidId, ParticipationStatus.VERIFIED, ActorState.REGISTERED);
        for (final Participation p : verifiedParticipants) {
            this.notificationProducerPort.createRaidEnd(raidId, p.getUserId());
        }

        this.events.publishEvent(new RaidCompletedEvent(raidId, now));
        log.info("레이드 완료 처리 — raidId={}, actorId={}, 알림 대상자={}",
                raidId, actorId, verifiedParticipants.size());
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

    private Raid requireManagedRaid(final UUID raidId, final UUID actorId) {
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!actorId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        return raid;
    }

    private Raid requireManagedRaidForUpdate(final UUID raidId, final UUID actorId) {
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!actorId.equals(raid.getCreatorId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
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
        return this.raidRepository.fetchCreatorNicknames(Set.of(creatorId)).get(creatorId);
    }

    /** 페이지 내 모든 레이드의 creator 닉네임을 배치 조회한다. */
    private Map<UUID, String> resolveNicknames(final Page<Raid> page) {
        if (page.isEmpty()) return Map.of();
        final Collection<UUID> creatorIds = page.getContent().stream()
                .map(Raid::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return this.raidRepository.fetchCreatorNicknames(creatorIds);
    }
}
