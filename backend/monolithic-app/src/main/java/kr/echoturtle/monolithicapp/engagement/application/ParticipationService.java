package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.dto.MyParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.dto.ShareCardResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.event.ParticipationAppliedEvent;
import kr.echoturtle.monolithicapp.engagement.event.ParticipationVerifiedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 참여 서비스 — 신청/QR 인증/취소/이력 조회/공유 카드 조회를 담당한다.
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipationService {

    private final ParticipationRepository participationRepository;
    private final RaidRepository raidRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserService userService;
    private final UuidV7Generator uuidV7Generator;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;
    private final NotificationProducerPort notificationProducerPort;
    private final TurtleExperienceService turtleExperienceService;
    private final Clock systemClock;
    private final QrTokenHasher qrTokenHasher;

    /**
     * 레이드 참여를 신청한다.
     *
     * <p>BR-RAID-007: 참여 시점의 {@link ActorState}를 {@code actorStateAtCreation} 필드에 snapshot하여
     * 이후 보상 자격 결정 근거를 영구 보존한다.</p>
     *
     * @param raidId 참여할 레이드 ID
     * @param userId 참여 사용자 ID
     * @return 생성된 참여 응답 DTO
     * @throws BusinessException 레이드 미존재(ENG_001), 참여 불가 상태(ENG_PART_003), 정원 초과(ENG_PART_002), 중복 참여(ENG_PART_001)
     * @since 2026-04-23
     */
    @Transactional(timeout = 30)
    public ParticipationResponse apply(final UUID raidId, final UUID userId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        // 외부 서비스 호출은 트랜잭션 진입 전 (Lock 보유 중 I/O로 인한 Connection Pool 고갈 회피)
        final UserResponse user = this.userService.findById(userId);
        final ActorState snapshot = "GUEST".equalsIgnoreCase(user.accountState())
                ? ActorState.GUEST : ActorState.REGISTERED;
        final AtomicBoolean applied = new AtomicBoolean(false);
        final AtomicBoolean created = new AtomicBoolean(false);

        // TransactionTemplate으로 DB 작업(Lock 획득 ~ INSERT)만 감싸 트랜잭션 범위 최소화
        final Participation participation = this.transactionTemplate.execute(status -> {
            // Pessimistic Write Lock — 정원 체크 시 동시성 보장 (ID 오름차순 lock 획득)
            final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                    .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
            if (raid.isExpiredAt(OffsetDateTime.now())) {
                throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
            }

            if (raid.getStatus() != RaidStatus.SCHEDULED && raid.getStatus() != RaidStatus.ACTIVE) {
                throw new BusinessException(EngagementErrorCode.RAID_NOT_OPEN);
            }

            final Participation existingParticipation = this.participationRepository.findByRaidIdAndUserId(raidId, userId)
                    .orElse(null);
            if (existingParticipation != null) {
                if (existingParticipation.getStatus() == ParticipationStatus.CANCELLED) {
                    existingParticipation.reapply();
                    applied.set(true);
                }
                return existingParticipation;
            }

            final long current = this.participationRepository.countByRaidIdAndStatusIn(
                    raidId, List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED));
            if (current >= raid.getCapacity()) {
                throw new BusinessException(EngagementErrorCode.CAPACITY_EXCEEDED);
            }

                final Participation newParticipation = Participation.builder()
                        .id(this.uuidV7Generator.next())
                        .raidId(raidId)
                        .userId(userId)
                        .actorStateAtCreation(snapshot)
                        .build();
                try {
                    applied.set(true);
                    created.set(true);
                    return this.participationRepository.saveAndFlush(newParticipation);
                } catch (DataIntegrityViolationException e) {
                    final Participation duplicatedParticipation = this.participationRepository.findByRaidIdAndUserId(raidId, userId)
                        .orElseThrow(() -> new BusinessException(EngagementErrorCode.DUPLICATE_PARTICIPATION, e));
                applied.set(false);
                return duplicatedParticipation;
            }
        });

        // 트랜잭션 커밋 이후 이벤트 발행 (transaction-management: 이벤트는 트랜잭션 밖에서 발행)
        if (applied.get()) {
            this.events.publishEvent(
                    new ParticipationAppliedEvent(participation.getId(), raidId, userId, snapshot));
            log.info("레이드 참여 신청 — participationId={}, raidId={}, userId={}, actorState={}",
                    participation.getId(), raidId, userId, snapshot);
            if (created.get() && snapshot == ActorState.REGISTERED) {
                this.turtleExperienceService.awardParticipationApplied(
                        participation.getId(),
                        raidId,
                        userId,
                        snapshot
                );
            }
        }
        return ParticipationResponse.from(participation, toUserSummary(user));
    }

    /**
     * QR 토큰으로 참여를 인증 처리한다.
     *
     * <p>동일한 {@code qr_token}이 이미 사용된 경우 ENG_007을 던진다.
     * 인증 후 {@link ParticipationVerifiedEvent}를 발행한다.</p>
     *
     * <p>동시 스캔 race 는 V2 마이그레이션의 partial UNIQUE index
     * {@code uq_engagement_participation_qr_token_used} 로 DB 레벨 방어된다.
     * 경합 발생 시 {@link DataIntegrityViolationException}을 catch하여 ENG_007로 매핑하고
     * 이미 인증된 Participation 을 반환한다.</p>
     *
     * @param participationId 인증할 참여 ID
     * @param req             QR 인증 요청 DTO (qrToken)
     * @return 인증된 참여 응답 DTO
     * @throws BusinessException 참여 미존재(ENG_006), QR 토큰 재사용(ENG_007), 상태 전이 불가(ENG_007)
     * @since 2026-04-23
     */
    @Transactional(timeout = 30)
    public ParticipationResponse verify(final UUID participationId, final QrVerifyRequest req) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(req, "req must not be null");

        final Participation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        final Raid raid = this.raidRepository.findById(participation.getRaidId())
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        final OffsetDateTime verifiedAt = OffsetDateTime.now(this.systemClock);

        if (raid.getStatus() != RaidStatus.ACTIVE || raid.getActiveQrTokenHash() == null) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_ACTIVE_FOR_QR);
        }
        if (!raid.hasUsableActiveQrSessionAt(verifiedAt)
                || !this.qrTokenHasher.matches(req.qrToken(), raid.getActiveQrTokenHash())) {
            throw new BusinessException(EngagementErrorCode.INVALID_QR_TOKEN);
        }

        if (this.participationRepository.existsByQrTokenUsed(req.qrToken())) {
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_REUSED);
        }

        try {
            participation.markVerified(req.qrToken(), verifiedAt);
            // save()를 명시적으로 호출하여 UNIQUE 위반(동시 인증) 시 DataIntegrityViolationException을 즉시 catch
            this.participationRepository.save(participation);
        } catch (DataIntegrityViolationException e) {
            // TOCTOU race: 동시 요청이 동일 QR 토큰으로 먼저 커밋한 경우 ENG_007 매핑
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_REUSED, e);
        } catch (IllegalStateException e) {
            if (participation.getStatus() == ParticipationStatus.VERIFIED
                    || participation.getStatus() == ParticipationStatus.COMPLETED) {
                throw new BusinessException(EngagementErrorCode.PARTICIPATION_ALREADY_VERIFIED, e);
            }
            throw new BusinessException(EngagementErrorCode.INVALID_QR_TOKEN, e);
        }

        this.events.publishEvent(new ParticipationVerifiedEvent(
                participation.getId(), participation.getRaidId(), participation.getUserId(),
                participation.getActorStateAtCreation(), verifiedAt));
        this.notificationProducerPort.createParticipationApproved(
                participation.getId(),
                participation.getRaidId(),
                participation.getUserId()
        );
        if (participation.getActorStateAtCreation() == ActorState.REGISTERED) {
            this.turtleExperienceService.awardParticipationVerified(
                    participation.getId(),
                    participation.getRaidId(),
                    participation.getUserId(),
                    participation.getActorStateAtCreation()
            );
        }

        final UserResponse user = this.userService.findById(participation.getUserId());
        log.info("QR 인증 완료 — participationId={}, raidId={}", participationId, participation.getRaidId());
        return ParticipationResponse.from(participation, toUserSummary(user));
    }

    /**
     * 참여를 취소한다 — 본인만 가능하며, COMPLETED 상태는 취소 불가하다.
     *
     * @param participationId 취소할 참여 ID
     * @param actorId         요청자 ID
     * @throws BusinessException 참여 미존재(ENG_006), 권한 없음(ENG_003), 이미 완료된 참여 취소 불가(ENG_010)
     * @since 2026-04-23
     */
    @Transactional(timeout = 30)
    public void cancel(final UUID participationId, final UUID actorId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        final Participation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        if (!actorId.equals(participation.getUserId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        final Raid raid = this.raidRepository.findById(participation.getRaidId())
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (!raid.canCancelAt(OffsetDateTime.now())) {
            throw new BusinessException(EngagementErrorCode.CANCELLATION_DEADLINE_PASSED);
        }
        try {
            participation.cancel(OffsetDateTime.now());
        } catch (IllegalStateException e) {
            // COMPLETED/CANCELLED 상태에서의 cancel() 호출은 ENG_010로 매핑
            throw new BusinessException(EngagementErrorCode.PARTICIPATION_ALREADY_COMPLETED, e);
        }
        log.info("참여 취소 — participationId={}, actorId={}", participationId, actorId);
    }

    /**
     * 참여 ID로 단건을 조회한다.
     *
     * @param participationId 참여 ID
     * @return 참여 응답 DTO
     * @throws BusinessException 참여 미존재 (ENG_006)
     * @since 2026-04-23
     */
    public ParticipationResponse findById(final UUID participationId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        final Participation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        final UserResponse user = this.userService.findById(participation.getUserId());
        return ParticipationResponse.from(participation, toUserSummary(user));
    }

    /**
     * 사용자의 참여 이력을 페이지 조회한다.
     *
     * <p>BR-RAID-007: GUEST 시절과 REGISTERED 시절의 참여가 동일한 user_id로 조회된다.
     * {@code description} 필드를 통해 보상 지급 여부를 자동으로 표시한다.</p>
     *
     * @param userId       사용자 ID
     * @param statusFilter 참여 상태 필터 (null이면 전체 조회)
     * @param pageable     페이지 설정
     * @return 내 참여 이력 페이지 응답
     * @since 2026-04-23
     */
    public PageResponse<MyParticipationResponse> findMyParticipations(
            final UUID userId,
            final ParticipationStatus statusFilter,
            final Pageable pageable) {
        Objects.requireNonNull(userId, "userId must not be null");
        final Page<Participation> page = (statusFilter == null)
                ? this.participationRepository.findByUserId(userId, pageable)
                : this.participationRepository.findByUserIdAndStatus(userId, statusFilter, pageable);
        final List<Participation> participations = page.getContent();
        final List<UUID> raidIds = participations.stream()
                .map(Participation::getRaidId)
                .distinct()
                .toList();
        final List<UUID> participationIds = participations.stream()
                .map(Participation::getId)
                .toList();
        final Map<UUID, Raid> raidsById = this.raidRepository.findAllById(raidIds)
                .stream()
                .collect(Collectors.toMap(Raid::getId, Function.identity()));
        final Map<UUID, Integer> earnedPointsByParticipationId = this.lookupEarnedPoints(userId, participationIds);
        final List<MyParticipationResponse> content = participations.stream()
                .map(participation -> toMyParticipation(participation, raidsById, earnedPointsByParticipationId))
                .toList();
        return new PageResponse<>(content, new PageResponse.PageMeta(
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        ));
    }

    /**
     * 참여 공유 카드 정보를 조회한다 — 비회원도 접근 가능하다.
     *
     * @param participationId 참여 ID
     * @return 공유 카드 응답 DTO
     * @throws BusinessException 참여 미존재(ENG_006) 또는 레이드 미존재(ENG_001)
     * @since 2026-04-23
     */
    public ShareCardResponse getShareCard(final UUID participationId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        final Participation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        final Raid raid = this.raidRepository.findById(participation.getRaidId())
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        final UserResponse user = this.userService.findById(participation.getUserId());
        return new ShareCardResponse(
                participation.getId(),
                raid.getId(),
                raid.getTitle(),
                raid.getLocationName(),
                user.nickname(),
                participation.getVerifiedAt(),
                "/share-cards/" + participation.getId() + ".png"
        );
    }

    private ParticipationResponse.UserSummary toUserSummary(final UserResponse user) {
        return new ParticipationResponse.UserSummary(
                user.id(), user.accountState(), user.role(), user.nickname());
    }

    private MyParticipationResponse toMyParticipation(
            final Participation participation,
            final Map<UUID, Raid> raidsById,
            final Map<UUID, Integer> earnedPointsByParticipationId) {
        final Raid raid = raidsById.get(participation.getRaidId());
        if (raid == null) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        }
        final Integer earnedPoints = participation.getActorStateAtCreation() == ActorState.REGISTERED
                ? earnedPointsByParticipationId.getOrDefault(participation.getId(), 0)
                : null;
        final String description = resolveParticipationDescription(participation, earnedPoints);
        return new MyParticipationResponse(
                participation.getId(),
                participation.getRaidId(),
                new MyParticipationResponse.RaidSummary(
                        raid.getId(), raid.getTitle(), raid.getStatus(), raid.getRaidType()),
                participation.getUserId(),
                participation.getActorStateAtCreation(),
                participation.getStatus(),
                participation.getAppliedAt(),
                participation.getVerifiedAt(),
                participation.getCompletedAt(),
                participation.getCancelledAt(),
                earnedPoints,
                description
        );
    }

    private Map<UUID, Integer> lookupEarnedPoints(final UUID userId, final List<UUID> participationIds) {
        // TODO: Story 07 RewardSettlementService 구현 후 ActivityLogRepository에서 조회
        if (participationIds.isEmpty()) {
            return Map.of();
        }
        return this.activityLogRepository.findByUserIdAndRefIdInAndActivityTypeIn(
                        userId,
                        participationIds,
                        List.of(ActivityType.PARTICIPATION_APPLIED, ActivityType.PARTICIPATION_VERIFIED)
                ).stream()
                .collect(Collectors.groupingBy(
                        ActivityLog::getRefId,
                        Collectors.summingInt(log -> log.getEarnedPoints() != null ? log.getEarnedPoints() : 0)
                ));
    }

    private String resolveParticipationDescription(final Participation participation, final Integer earnedPoints) {
        if (participation.getActorStateAtCreation() == ActorState.GUEST) {
            return "비회원 참여 - 경험치 지급 없음";
        }
        final int resolvedPoints = earnedPoints != null ? earnedPoints : 0;
        if (resolvedPoints >= 25) {
            return "참여 신청 + QR 인증 보상 지급";
        }
        if (resolvedPoints >= 5) {
            return "참여 신청 보상 지급";
        }
        return "회원 참여 - 경험치 지급 이력 없음";
    }
}
