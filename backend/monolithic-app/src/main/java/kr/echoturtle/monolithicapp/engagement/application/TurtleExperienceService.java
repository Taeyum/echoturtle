package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgeProgressSnapshot;
import kr.echoturtle.monolithicapp.engagement.application.policy.PointPolicy;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.domain.UserBadge;
import kr.echoturtle.monolithicapp.engagement.event.PointsEarnedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 거북이 경험치 적립 서비스 — 참여/인증/호스트 보너스 적립 및 뱃지 수여를 담당한다.
 *
 * <p>경험치 적립은 Pessimistic Lock({@code TurtleRepository#findByIdForUpdate})으로 동시 업데이트를 차단한다.</p>
 * <p>뱃지 수여 시 {@code BadgeRepository#findByCodeIn}으로 단일 IN 쿼리를 사용한다 (N+1 방지).</p>
 * <p>포인트 적립 알림은 AFTER_COMMIT {@code PointsEarnedEvent}로 분리하여 알림 실패가
 * 포인트 적립 트랜잭션을 롤백시키지 않는다 (ADR-986 패턴).</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TurtleExperienceService {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final TurtleRepository turtleRepository;
    private final ActivityLogRepository activityLogRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final UuidV7Generator uuidV7Generator;
    private final PointPolicy pointPolicy;
    private final BadgePolicy badgePolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock systemClock;

    @Transactional(timeout = 30)
    public void awardParticipationApplied(
            final UUID participationId,
            final UUID raidId,
            final UUID userId,
            final ActorState actorStateAtCreation) {
        if (actorStateAtCreation != ActorState.REGISTERED) {
            return;
        }
        final int reward = this.pointPolicy.participationApplyReward();
        this.awardPoints(
                userId,
                reward,
                ActivityType.PARTICIPATION_APPLIED,
                "레이드 참여 신청 보상",
                "APPLY:" + raidId + ":" + userId,
                participationId,
                raidId,
                "PARTICIPATION_APPLIED"
        );
    }

    @Transactional(timeout = 30)
    public void awardParticipationVerified(
            final UUID participationId,
            final UUID raidId,
            final UUID userId,
            final ActorState actorStateAtCreation) {
        if (actorStateAtCreation != ActorState.REGISTERED) {
            return;
        }
        final int reward = this.pointPolicy.participationVerifyReward();
        this.awardPoints(
                userId,
                reward,
                ActivityType.PARTICIPATION_VERIFIED,
                "QR 인증 완료 보상",
                "VERIFY:" + raidId + ":" + userId,
                participationId,
                raidId,
                "PARTICIPATION_VERIFIED"
        );
    }

    @Transactional(timeout = 30)
    public void awardCitizenHostBonus(final Raid raid, final int verifiedCount) {
        if (raid.getRaidType() != RaidType.CITIZEN || raid.getCreatorId() == null) {
            return;
        }
        final int reward = this.pointPolicy.calculateCitizenHostBonus(verifiedCount);
        if (reward <= 0) {
            return;
        }
        this.awardPoints(
                raid.getCreatorId(),
                reward,
                ActivityType.HOST_BONUS_AWARDED,
                "시민 클린업 주최 보너스",
                "HOST_BONUS:" + raid.getId(),
                raid.getId(),
                raid.getId(),
                "HOST_BONUS_AWARDED"
        );
    }

    private void awardPoints(
            final UUID userId,
            final int reward,
            final ActivityType activityType,
            final String description,
            final String dedupKey,
            final UUID refId,
            final UUID raidId,
            final String notificationSource) {
        if (reward <= 0) {
            return;
        }

        final ActivityLog rewardLog = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .activityType(activityType)
                .refId(refId)
                .earnedPoints(reward)
                .pointPolicyVersion(PointPolicy.VERSION)
                .description(description)
                .dedupKey(dedupKey)
                .occurredAt(OffsetDateTime.now(this.systemClock))
                .build();

        try {
            this.activityLogRepository.saveAndFlush(rewardLog);
        } catch (DataIntegrityViolationException e) {
            log.info("경험치 중복 지급 SKIP: dedupKey={}, activityType={}, userId={}",
                    dedupKey, activityType, userId);
            return;
        }

        final Turtle turtle = this.turtleRepository.findByIdForUpdate(userId)
                .orElseGet(() -> {
                    try {
                        return this.turtleRepository.save(Turtle.builder().userId(userId).build());
                    } catch (DataIntegrityViolationException dup) {
                        return this.turtleRepository.findByIdForUpdate(userId)
                                .orElseThrow(() -> new IllegalStateException("Turtle 생성/조회 race: userId=" + userId));
                    }
                });
        turtle.addPoints(reward);
        this.awardBadgesIfEligible(userId, turtle.getTotalPoints());
        this.eventPublisher.publishEvent(new PointsEarnedEvent(raidId, userId, reward, notificationSource));
    }

    private void awardBadgesIfEligible(final UUID userId, final int totalPoints) {
        final BadgeProgressSnapshot snapshot = new BadgeProgressSnapshot(
                totalPoints,
                this.activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED),
                this.activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED),
                this.calculateMaxVerifiedStreakDays(userId),
                this.activityLogRepository.countByUserIdAndActivityType(userId, ActivityType.HOST_BONUS_AWARDED)
        );
        final List<String> eligibleCodes = this.badgePolicy.evaluateBadgesToAward(snapshot);
        if (eligibleCodes.isEmpty()) {
            return;
        }

        final Map<String, Badge> badgeByCode = this.badgeRepository.findByCodeIn(eligibleCodes)
                .stream()
                .collect(Collectors.toMap(Badge::getCode, Function.identity()));

        final List<UUID> candidateBadgeIds = badgeByCode.values().stream()
                .map(Badge::getId)
                .toList();
        final Set<UUID> alreadyOwnedBadgeIds = this.userBadgeRepository
                .findByUserIdAndBadgeIdIn(userId, candidateBadgeIds)
                .stream()
                .map(UserBadge::getBadgeId)
                .collect(Collectors.toSet());

        for (final String code : eligibleCodes) {
            final Badge badge = badgeByCode.get(code);
            if (badge != null && !alreadyOwnedBadgeIds.contains(badge.getId())) {
                this.awardSingleBadge(userId, badge);
            }
        }
    }

    private void awardSingleBadge(final UUID userId, final Badge badge) {
        final UserBadge userBadge = UserBadge.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .badgeId(badge.getId())
                .build();
        this.userBadgeRepository.save(userBadge);

        final ActivityLog badgeLog = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .activityType(ActivityType.BADGE_AWARDED)
                .refId(badge.getId())
                .earnedPoints(0)
                .pointPolicyVersion(PointPolicy.VERSION)
                .description("뱃지 수여: " + badge.getCode())
                .occurredAt(OffsetDateTime.now(this.systemClock))
                .build();
        this.activityLogRepository.save(badgeLog);
    }

    private int calculateMaxVerifiedStreakDays(final UUID userId) {
        final List<ActivityLog> verifiedLogs = this.activityLogRepository
                .findByUserIdAndActivityTypeOrderByOccurredAtDesc(userId, ActivityType.PARTICIPATION_VERIFIED);
        if (verifiedLogs.isEmpty()) {
            return 0;
        }

        final Set<LocalDate> uniqueDates = new HashSet<>();
        int bestStreak = 0;
        int currentStreak = 0;
        LocalDate previousDate = null;

        for (final ActivityLog log : verifiedLogs) {
            final LocalDate currentDate = log.getOccurredAt().atZoneSameInstant(KST).toLocalDate();
            if (!uniqueDates.add(currentDate)) {
                continue;
            }
            if (previousDate == null) {
                currentStreak = 1;
            } else if (currentDate.plusDays(1).equals(previousDate)) {
                currentStreak += 1;
            } else {
                currentStreak = 1;
            }
            bestStreak = Math.max(bestStreak, currentStreak);
            previousDate = currentDate;
        }

        return bestStreak;
    }
}
