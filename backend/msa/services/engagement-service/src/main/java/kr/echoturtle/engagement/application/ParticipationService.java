package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.event.ParticipationAppliedEvent;
import kr.echoturtle.engagement.application.event.ParticipationCompletedEvent;
import kr.echoturtle.engagement.application.event.ParticipationVerifiedEvent;
import kr.echoturtle.engagement.application.policy.PointPolicy;
import kr.echoturtle.engagement.application.query.MyParticipationView;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 참여 서비스 — 신청/인증/취소/재신청 및 참여 이력 조회를 담당한다.
 *
 * <p>정원 초과 방지를 위해 {@link RaidRepository#findByIdForUpdate}로 Pessimistic Lock 을 획득한다.
 * 참여자 판정은 APPLIED/VERIFIED 활성 상태 기반으로 수행한다.</p>
 *
 * <p>도메인 상태 전이 후 {@link EngagementEventPublisher}를 통해 Outbox 에 이벤트를 저장한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipationService {

    private static final List<ParticipationStatus> ACTIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED);

    private final EngagementParticipationRepository participationRepository;
    private final RaidRepository raidRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock systemClock;
    private final EngagementEventPublisher eventPublisher;
    private final HostQrTokenGenerator hostQrTokenGenerator;
    private final ActivityLogService activityLogService;
    private final ActivityLogRepository activityLogRepository;
    private final PointPolicy pointPolicy;
    private final TurtleStatsService turtleStatsService;

    /**
     * 레이드 참여를 신청한다.
     *
     * <p>정원 초과 여부 확인을 위해 Pessimistic Lock 으로 레이드를 조회한다.
     * 취소 상태의 기존 참여가 있으면 재신청 처리한다.</p>
     *
     * @param raidId       레이드 ID
     * @param userId       참여 사용자 ID
     * @param actorState   참여 시점의 계정 상태 (BR-RAID-007 기준)
     * @return 생성 또는 재신청된 참여 엔티티
     * @throws BusinessException 레이드 미존재 (ENG_001), 정원 초과 (ENG_PART_002),
     *                            레이드 상태 불가 (ENG_PART_003), 중복 참여 (ENG_PART_001)
     * @since 2026-05-11
     */
    @Transactional
    public EngagementParticipation apply(final UUID raidId, final UUID userId, final ActorState actorState) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(actorState, "actorState must not be null");

        final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (raid.getStatus() != RaidStatus.SCHEDULED && raid.getStatus() != RaidStatus.ACTIVE) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_OPEN);
        }

        final var existing = this.participationRepository.findByRaidIdAndUserId(raidId, userId);
        if (existing.isPresent()) {
            final EngagementParticipation part = existing.get();
            if (part.getStatus() == ParticipationStatus.CANCELLED) {
                this.checkCapacity(raidId, raid.getCapacity());
                part.reapply();
                final OffsetDateTime reappliedAt = OffsetDateTime.now(this.systemClock);
                this.eventPublisher.publish(new ParticipationAppliedEvent(
                        part.getId(), raidId, userId, actorState, reappliedAt));
                if (actorState == ActorState.REGISTERED) {
                    final int reward = this.pointPolicy.participationApplyReward();
                    this.activityLogService.record(
                            userId,
                            ActivityType.PARTICIPATION_APPLIED,
                            raidId,
                            "레이드 참여 재신청",
                            "APPLY:" + raidId + ":" + userId,
                            reward,
                            reappliedAt);
                    if (reward > 0) {
                        final TurtleStats stats = this.turtleStatsService.addPoints(userId, reward);
                        this.turtleStatsService.awardEligibleBadges(userId, stats.getTotalPoints(), raidId);
                    }
                }
                log.info("참여 재신청 — participationId={}, raidId={}, userId={}", part.getId(), raidId, userId);
                return part;
            }
            throw new BusinessException(EngagementErrorCode.DUPLICATE_PARTICIPATION);
        }

        this.checkCapacity(raidId, raid.getCapacity());
        final EngagementParticipation participation = EngagementParticipation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(actorState)
                .build();
        this.participationRepository.save(participation);
        final OffsetDateTime appliedAt = OffsetDateTime.now(this.systemClock);
        this.eventPublisher.publish(new ParticipationAppliedEvent(
                participation.getId(), raidId, userId, actorState, appliedAt));
        if (actorState == ActorState.REGISTERED) {
            final int reward = this.pointPolicy.participationApplyReward();
            this.activityLogService.record(
                    userId,
                    ActivityType.PARTICIPATION_APPLIED,
                    raidId,
                    "레이드 참여 신청",
                    "APPLY:" + raidId + ":" + userId,
                    reward,
                    appliedAt);
            if (reward > 0) {
                final TurtleStats stats = this.turtleStatsService.addPoints(userId, reward);
                this.turtleStatsService.awardEligibleBadges(userId, stats.getTotalPoints(), raidId);
            }
        }
        log.info("참여 신청 — participationId={}, raidId={}, userId={}, actorState={}",
                participation.getId(), raidId, userId, actorState);
        return participation;
    }

    /**
     * QR 코드를 검증하여 참여를 인증 처리한다 — raidId + userId 기반.
     *
     * <p>레이드 ID 와 사용자 ID 로 참여를 조회한 후 QR 토큰 해시를 검증한다.
     * APPLIED → VERIFIED 전이를 수행한다.</p>
     *
     * @param raidId      레이드 ID
     * @param userId      참여 사용자 ID
     * @param qrTokenHash 사용된 QR 토큰 해시
     * @param now         현재 시각
     * @return 인증된 참여 엔티티
     * @throws BusinessException 참여 미존재 (ENG_006), QR 토큰 재사용 (ENG_007)
     * @since 2026-05-11
     */
    @Transactional
    public EngagementParticipation markVerified(
            final UUID raidId, final UUID userId, final String qrTokenHash, final OffsetDateTime now) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(qrTokenHash, "qrTokenHash must not be null");

        final EngagementParticipation participation = this.participationRepository.findByRaidIdAndUserId(raidId, userId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        try {
            participation.markVerified(qrTokenHash, now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_REUSED, e);
        }
        this.eventPublisher.publish(new ParticipationVerifiedEvent(
                participation.getId(), raidId, userId, now));
        this.rewardVerifiedParticipation(userId, raidId, participation, now);
        log.info("참여 인증 완료 — raidId={}, userId={}", raidId, userId);
        return participation;
    }

    /**
     * QR 코드를 검증하여 참여를 인증 처리한다 — APPLIED → VERIFIED 전이.
     *
     * @param participationId 참여 ID
     * @param qrTokenHash     사용된 QR 토큰 해시
     * @return 인증된 참여 엔티티
     * @throws BusinessException 참여 미존재 (ENG_006), 상태 전이 불가 (ENG_007)
     * @since 2026-05-11
     */
    @Transactional
    public EngagementParticipation verify(final UUID participationId, final String qrTokenHash) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(qrTokenHash, "qrTokenHash must not be null");

        final EngagementParticipation participation = this.participationRepository.findByIdForUpdate(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        final OffsetDateTime verifiedAt = OffsetDateTime.now(this.systemClock);
        try {
            participation.markVerified(qrTokenHash, verifiedAt);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_REUSED, e);
        }
        this.eventPublisher.publish(new ParticipationVerifiedEvent(
                participation.getId(), participation.getRaidId(), participation.getUserId(), verifiedAt));
        this.rewardVerifiedParticipation(
                participation.getUserId(), participation.getRaidId(), participation, verifiedAt);
        log.info("참여 인증 완료 — participationId={}, raidId={}", participationId, participation.getRaidId());
        return participation;
    }

    /**
     * 참여를 취소 처리한다 — APPLIED|VERIFIED → CANCELLED 전이.
     *
     * @param participationId 참여 ID
     * @param requesterId     요청자 ID (본인 확인)
     * @throws BusinessException 참여 미존재 (ENG_006), 권한 없음 (ENG_003), 상태 전이 불가 (ENG_005)
     * @since 2026-05-11
     */
    @Transactional
    public void cancel(final UUID participationId, final UUID requesterId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final EngagementParticipation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        if (!requesterId.equals(participation.getUserId())) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        try {
            participation.cancel(now);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.INVALID_PARTICIPATION_STATE, e);
        }
        log.info("참여 취소 — participationId={}, requesterId={}", participationId, requesterId);
    }

    /**
     * 레이드 완료 정산 시 VERIFIED 참여를 COMPLETED 로 전이한다.
     *
     * @param raidId 레이드 ID
     * @since 2026-05-11
     */
    @Transactional
    public void completeAllVerified(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final List<EngagementParticipation> verified = this.participationRepository
                .findByRaidIdAndStatusIn(raidId, List.of(ParticipationStatus.VERIFIED));
        for (final EngagementParticipation p : verified) {
            p.markCompleted(now);
            this.eventPublisher.publish(new ParticipationCompletedEvent(
                    p.getId(), raidId, p.getUserId(), 0, now));
        }
        log.info("참여 완료 정산 — raidId={}, completedCount={}", raidId, verified.size());
    }

    /**
     * 사용자의 전체 참여 이력을 페이지 조회한다.
     *
     * @param userId   사용자 ID
     * @param pageable 페이지 설정
     * @return 참여 페이지
     * @since 2026-05-11
     */
    public Page<EngagementParticipation> findByUserId(final UUID userId, final Pageable pageable) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.participationRepository.findByUserId(userId, pageable);
    }

    /**
     * 특정 레이드의 활성 참여자가 주어진 사용자인지 확인한다.
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 활성 참여자이면 true
     * @since 2026-05-11
     */
    public boolean isActiveParticipant(final UUID raidId, final UUID userId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        return this.participationRepository.findByRaidIdAndUserId(raidId, userId)
                .map(EngagementParticipation::isActive)
                .orElse(false);
    }

    /**
     * raw QR 토큰으로 참여를 인증한다 — 외부 path ({@code PATCH /participations/{id}/verify}) 전용.
     *
     * <p>raw 토큰을 {@link HostQrTokenGenerator#hashToken} 으로 SHA-256 변환 후
     * 해당 참여의 레이드 {@code active_qr_token_hash} 와 비교한다.
     * 불일치 시 {@link EngagementErrorCode#QR_TOKEN_INVALID} 예외가 발생한다.</p>
     *
     * <p>본인 확인: participationId 의 userId 가 requesterId 와 일치해야 한다.
     * 불일치 시 {@link EngagementErrorCode#PARTICIPATION_FORBIDDEN} 예외가 발생한다.</p>
     *
     * @param participationId 참여 ID
     * @param requesterId     요청자 사용자 ID
     * @param rawQrToken      클라이언트가 제출한 raw QR 토큰
     * @return 인증된 참여 엔티티
     * @throws BusinessException 참여 미존재 (ENG_006), 권한 없음 (ENG_022),
     *                            QR 토큰 불일치 (ENG_021), 상태 전이 불가 (ENG_007)
     * @since 2026-05-17
     */
    @Transactional
    public EngagementParticipation verifyByRawToken(
            final UUID participationId,
            final UUID requesterId,
            final String rawQrToken) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        Objects.requireNonNull(rawQrToken, "rawQrToken must not be null");

        final EngagementParticipation participation = this.participationRepository.findByIdForUpdate(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));

        if (!requesterId.equals(participation.getUserId())) {
            throw new BusinessException(EngagementErrorCode.PARTICIPATION_FORBIDDEN);
        }

        final Raid raid = this.raidRepository.findById(participation.getRaidId())
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        final String computedHash = this.hostQrTokenGenerator.hashToken(rawQrToken);
        if (!computedHash.equals(raid.getActiveQrTokenHash())) {
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_INVALID);
        }

        final OffsetDateTime verifiedAt = OffsetDateTime.now(this.systemClock);
        try {
            participation.markVerified(computedHash, verifiedAt);
        } catch (final IllegalStateException e) {
            throw new BusinessException(EngagementErrorCode.QR_TOKEN_REUSED, e);
        }

        this.eventPublisher.publish(new ParticipationVerifiedEvent(
                participation.getId(), participation.getRaidId(), participation.getUserId(), verifiedAt));
        this.rewardVerifiedParticipation(
                participation.getUserId(), participation.getRaidId(), participation, verifiedAt);
        log.info("외부 path 참여 인증 완료 — participationId={}, raidId={}", participationId, participation.getRaidId());
        return participation;
    }

    /**
     * QR 인증 완료 시점의 공통 보상 정산 흐름.
     *
     * <p>{@link #markVerified}, {@link #verify}, {@link #verifyByRawToken} 세 경로가
     * 공통으로 호출한다. monolithic 의 {@code ParticipationVerifiedNotifier} listener
     * 가 동등하게 수행하던 보상 chain (활동 로그 적재 → 포인트 적립 → 뱃지 평가) 를
     * inline 으로 통합한다.</p>
     *
     * <p>{@link ActorState#GUEST} 참여자는 BR-RAID-007 에 따라 활동 로그 적재 자체를
     * skip 한다. dedupKey {@code VERIFY:{raidId}:{userId}} UNIQUE 위반 시
     * {@link ActivityLogService#record} 가 false 를 반환하여 {@link #addPoints} 와
     * {@link #awardEligibleBadges} 재실행을 차단한다 (재시도 시 포인트 재지급 방지).</p>
     *
     * @param userId        보상 수령 사용자 ID
     * @param raidId        연관 레이드 ID
     * @param participation 인증 처리된 참여 엔티티 (actorStateAtCreation 평가용)
     * @param now           정산 기준 시각 (record / awarded_at 동기화용)
     * @since 2026-05-20
     */
    private void rewardVerifiedParticipation(
            final UUID userId,
            final UUID raidId,
            final EngagementParticipation participation,
            final OffsetDateTime now) {
        if (participation.getActorStateAtCreation() != ActorState.REGISTERED) {
            return;
        }
        final int reward = this.pointPolicy.participationVerifyReward();
        this.activityLogService.record(
                userId,
                ActivityType.PARTICIPATION_VERIFIED,
                raidId,
                "QR 인증 완료",
                "VERIFY:" + raidId + ":" + userId,
                reward,
                now);
        if (reward > 0) {
            final TurtleStats stats = this.turtleStatsService.addPoints(userId, reward);
            this.turtleStatsService.awardEligibleBadges(userId, stats.getTotalPoints(), raidId);
        }
    }

    private void checkCapacity(final UUID raidId, final int capacity) {
        final long count = this.participationRepository.countByRaidIdAndStatusIn(raidId, ACTIVE_STATUSES);
        if (count >= capacity) {
            throw new BusinessException(EngagementErrorCode.CAPACITY_EXCEEDED);
        }
    }

    /**
     * 내 참여 이력을 raid + earnedPoints + description 과 함께 페이지 조회한다.
     *
     * <p>application-layer projection ({@link MyParticipationView}) 으로 반환하여 api.dto
     * 의존을 회피한다. controller 가 byte-equal 응답 DTO 로 wire 한다. raid 는 batch fetch
     * 로 N+1 을 회피하고, earnedPoints 는 ActivityLog 에서 PARTICIPATION_APPLIED +
     * PARTICIPATION_VERIFIED 합산으로 산출한다. description 은 BR-RAID-007 정책에 따라
     * GUEST/REGISTERED + 적립 포인트 구간으로 자동 분기한다.</p>
     *
     * @param userId       사용자 ID
     * @param statusFilter 참여 상태 필터 (null 이면 전체)
     * @param pageable     페이지 설정
     * @return projection 페이지 ({@link MyParticipationView})
     * @since 2026-05-20
     */
    public Page<MyParticipationView> findMyParticipations(
            final UUID userId, final ParticipationStatus statusFilter, final Pageable pageable) {
        Objects.requireNonNull(userId, "userId must not be null");
        final Page<EngagementParticipation> page = (statusFilter == null)
                ? this.participationRepository.findByUserId(userId, pageable)
                : this.participationRepository.findByUserIdAndStatus(userId, statusFilter, pageable);
        final List<EngagementParticipation> participations = page.getContent();
        if (participations.isEmpty()) {
            return page.map(this::toMyParticipationViewFallback);
        }
        final List<UUID> raidIds = participations.stream()
                .map(EngagementParticipation::getRaidId)
                .distinct()
                .toList();
        final List<UUID> participationIds = participations.stream()
                .map(EngagementParticipation::getId)
                .toList();
        final Map<UUID, Raid> raidsById = this.raidRepository.findAllById(raidIds).stream()
                .collect(Collectors.toMap(Raid::getId, Function.identity()));
        final Map<UUID, Integer> earnedPointsByParticipationId =
                this.lookupEarnedPoints(userId, participationIds);
        return page.map(p -> toMyParticipationView(p, raidsById, earnedPointsByParticipationId));
    }

    private MyParticipationView toMyParticipationView(
            final EngagementParticipation participation,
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
        return new MyParticipationView(participation, raid, earnedPoints, description);
    }

    private MyParticipationView toMyParticipationViewFallback(final EngagementParticipation participation) {
        // empty page 시에는 도달하지 않지만 Page.map 시그니처를 위해 유지
        throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
    }

    private Map<UUID, Integer> lookupEarnedPoints(final UUID userId, final List<UUID> participationIds) {
        if (participationIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return this.activityLogRepository.findByUserIdAndRefIdInAndActivityTypeIn(
                        userId,
                        participationIds,
                        List.of(ActivityType.PARTICIPATION_APPLIED, ActivityType.PARTICIPATION_VERIFIED))
                .stream()
                .collect(Collectors.groupingBy(
                        ActivityLog::getRefId,
                        Collectors.summingInt(log -> log.getEarnedPoints() != null ? log.getEarnedPoints() : 0)));
    }

    private String resolveParticipationDescription(
            final EngagementParticipation participation, final Integer earnedPoints) {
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
