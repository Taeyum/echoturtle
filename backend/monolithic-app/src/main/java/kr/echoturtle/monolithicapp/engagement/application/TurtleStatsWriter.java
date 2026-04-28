package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.engagement.application.policy.PointPolicy;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import kr.echoturtle.monolithicapp.engagement.domain.Badge;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.domain.UserBadge;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 거북이 통계 쓰기 전담 Bean.
 *
 * <p>Optimistic Lock({@code @Version on Turtle}) 충돌 재시도를 위해 {@link RewardSettlementService}와
 * 별도 Bean으로 분리한다. Spring AOP 프록시 구조상 재시도 로직과 {@code @Transactional(REQUIRES_NEW)}가
 * 같은 Bean에 있으면 재시도 시 트랜잭션이 재시작되지 않아 동일한 Optimistic Lock 충돌이 반복된다.
 * 본 Bean에서는 {@link #settleOne}이 {@code REQUIRES_NEW}로 선언되고, 호출자
 * {@link RewardSettlementService#processChunk}가 수동 retry 루프를 감싸는 구조를 사용한다.</p>
 *
 * <p>Connection Pool 영향: {@code REQUIRES_NEW} 사용 시 호출자 트랜잭션과 별도 커넥션이 소비된다.
 * 현재 단일 인스턴스 가정이므로 Redisson 분산락 미사용.</p>
 *
 * @since 2026-04-23
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TurtleStatsWriter {

    private final TurtleRepository turtleRepository;
    private final ActivityLogRepository activityLogRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final UuidV7Generator uuidV7Generator;
    private final PointPolicy pointPolicy;
    private final BadgePolicy badgePolicy;
    private final NotificationProducerPort notificationProducerPort;

    /**
     * 단일 참여자의 레이드 완료 보상을 REQUIRES_NEW 트랜잭션에서 정산한다.
     *
     * <p>Optimistic Lock 충돌 시 {@link OptimisticLockingFailureException}이 발생한다.
     * 재시도 제어는 호출자({@link RewardSettlementService})의 수동 retry 루프에서 수행한다.
     * 매 재시도마다 새 트랜잭션이 열려야 의미 있는 재시도가 가능하므로 {@code REQUIRES_NEW}가 필수다.</p>
     *
     * <p>처리 순서: Participation.markCompleted → Turtle.addPoints(신규 거북이 생성 포함)
     * → ActivityLog INSERT → BadgePolicy 평가 → 미보유 뱃지 UserBadge INSERT + ActivityLog INSERT</p>
     *
     * @param participation 정산 대상 참여 엔티티 (status=VERIFIED, actorStateAtCreation=REGISTERED)
     * @throws OptimisticLockingFailureException 동시 수정으로 인한 버전 충돌 발생 시
     * @since 2026-04-23
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 30)
    public void settleOne(final Participation participation) {
        int reward = this.pointPolicy.calculateRaidCompletionReward(
                participation.getActorStateAtCreation(),
                ParticipationStatus.COMPLETED
        );
        if (reward <= 0) {
            return;
        }

        participation.markCompleted(OffsetDateTime.now());

        Turtle turtle = this.turtleRepository.findById(participation.getUserId())
                .orElseGet(() -> this.turtleRepository.save(
                        Turtle.builder().userId(participation.getUserId()).build()
                ));
        turtle.addPoints(reward);

        ActivityLog raidLog = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(participation.getUserId())
                .activityType(ActivityType.RAID_COMPLETED)
                .refId(participation.getRaidId())
                .earnedPoints(reward)
                .pointPolicyVersion(PointPolicy.VERSION)
                .description("레이드 완료 보상 (BR-RAID-007)")
                .occurredAt(OffsetDateTime.now())
                .build();
        this.activityLogRepository.save(raidLog);

        this.awardBadgesIfEligible(participation.getUserId(), turtle.getTotalPoints());

        this.notificationProducerPort.createPointsEarned(
                participation.getRaidId(),
                participation.getUserId(),
                reward,
                "RAID_COMPLETED"
        );
    }

    /**
     * 누적 포인트 임계값 도달 여부를 평가하고 미보유 뱃지를 수여한다.
     *
     * <p>뱃지 수여 시 {@link ActivityType#BADGE_AWARDED} ActivityLog를 추가 INSERT한다.
     * {@code existsByUserIdAndBadgeId} 조회로 중복 수여를 방지한다.</p>
     *
     * @param userId      수여 대상 사용자 ID
     * @param totalPoints 현재 누적 포인트
     * @since 2026-04-23
     */
    private void awardBadgesIfEligible(final UUID userId, final int totalPoints) {
        List<String> eligibleCodes = this.badgePolicy.evaluateBadgesToAward(totalPoints);
        if (eligibleCodes.isEmpty()) {
            return;
        }

        for (String code : eligibleCodes) {
            this.badgeRepository.findByCode(code).ifPresent(badge -> {
                if (!this.userBadgeRepository.existsByUserIdAndBadgeId(userId, badge.getId())) {
                    this.awardSingleBadge(userId, badge);
                }
            });
        }
    }

    /**
     * 단일 뱃지를 수여하고 ActivityLog에 기록한다.
     *
     * @param userId 수여 대상 사용자 ID
     * @param badge  수여할 뱃지 엔티티
     * @since 2026-04-23
     */
    private void awardSingleBadge(final UUID userId, final Badge badge) {
        UserBadge userBadge = UserBadge.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .badgeId(badge.getId())
                .build();
        this.userBadgeRepository.save(userBadge);

        ActivityLog badgeLog = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .activityType(ActivityType.BADGE_AWARDED)
                .refId(badge.getId())
                .earnedPoints(0)
                .pointPolicyVersion(PointPolicy.VERSION)
                .description("뱃지 수여: " + badge.getCode())
                .occurredAt(OffsetDateTime.now())
                .build();
        this.activityLogRepository.save(badgeLog);

        log.info("뱃지 수여 완료: userId={}, badge={}", userId, badge.getCode());
    }

    /**
     * Optimistic Lock 재시도 한도 초과 시 RETRY_EXCEEDED ActivityLog를 기록한다.
     *
     * <p>호출자({@link RewardSettlementService})의 수동 retry 루프 종료 후 외부 Bean으로 호출된다.
     * Spring AOP 프록시를 통과하므로 {@code REQUIRES_NEW} 트랜잭션이 올바르게 적용된다.
     * 호출자에 활성 트랜잭션이 없어도 본 메서드는 독립적으로 커밋된다.</p>
     *
     * @param participation 재시도 한도를 초과한 참여 엔티티
     * @since 2026-04-23
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 10)
    public void recordRetryExceeded(final Participation participation) {
        ActivityLog retryLog = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(participation.getUserId())
                .activityType(ActivityType.RETRY_EXCEEDED)
                .refId(participation.getRaidId())
                .earnedPoints(0)
                .pointPolicyVersion(PointPolicy.VERSION)
                .description("Optimistic Lock 재시도 3회 초과 — participationId=" + participation.getId())
                .occurredAt(OffsetDateTime.now())
                .build();
        this.activityLogRepository.save(retryLog);
    }
}
