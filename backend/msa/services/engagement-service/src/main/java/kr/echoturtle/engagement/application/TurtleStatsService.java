package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.engagement.application.event.BadgeAwardedEvent;
import kr.echoturtle.engagement.application.policy.BadgePolicy;
import kr.echoturtle.engagement.application.policy.BadgeProgressSnapshot;
import kr.echoturtle.engagement.application.policy.PointPolicy;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 거북이 통계 서비스 — 포인트 적립, 통계 조회, 뱃지 보유 ID 조회를 담당한다.
 *
 * <p>포인트 적립 시 Pessimistic Lock({@link TurtleStatsRepository#findByIdForUpdate})으로
 * 동시 업데이트를 제어하고 {@code @Version} Optimistic Lock 으로 이중 보호한다.</p>
 *
 * <p>뱃지 수여 시 {@link BadgePolicy} 5 축 평가(참여 신청/QR 인증 횟수/연속 인증 일수/
 * 누적 포인트/주최 보너스)를 수행하며, {@link EngagementEventPublisher}를 통해
 * {@link BadgeAwardedEvent}를 Outbox 에 저장한다.</p>
 *
 * <p>뱃지 중복 방지는 두 단계로 보장한다.
 * ① 사전 조회 — {@link UserBadgeRepository#findByUserIdAndBadgeIdIn} 으로 이미 보유한 뱃지를 제외.
 * ② UNIQUE race — {@link UserBadgeRepository#saveAndFlush} 시 {@link DataIntegrityViolationException}
 * 이 발생하면 silent skip 처리한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TurtleStatsService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final TurtleStatsRepository turtleStatsRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final UuidV7Generator uuidV7Generator;
    private final EngagementEventPublisher eventPublisher;
    private final Clock systemClock;
    private final BadgePolicy badgePolicy;
    private final PointPolicy pointPolicy;
    private final ActivityLogRepository activityLogRepository;
    private final ActivityLogService activityLogService;

    /**
     * 사용자 ID 로 거북이 통계를 조회한다.
     *
     * <p>거북이 엔티티가 존재하지 않는 경우 메모리상 기본값 인스턴스를 반환한다
     * (DB INSERT 는 첫 보상 정산 시 발생한다).</p>
     *
     * @param userId 사용자 ID
     * @return 거북이 통계 엔티티
     * @since 2026-05-11
     */
    public TurtleStats findByUserId(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.turtleStatsRepository.findById(userId)
                .orElseGet(() -> TurtleStats.builder().userId(userId).build());
    }

    /**
     * 사용자에게 포인트를 적립하고 레벨업 정책을 적용한다.
     *
     * <p>거북이 통계가 없으면 신규 생성 후 적립한다.
     * 수거 횟수를 1 증가시킨다.</p>
     *
     * @param userId 사용자 ID
     * @param points 적립할 포인트 (0 이하면 무시)
     * @return 포인트 적립 후 거북이 통계 엔티티
     * @since 2026-05-11
     */
    @Transactional
    public TurtleStats addPoints(final UUID userId, final int points) {
        Objects.requireNonNull(userId, "userId must not be null");

        final TurtleStats stats = this.turtleStatsRepository.findByIdForUpdate(userId)
                .orElseGet(() -> {
                    final TurtleStats newStats = TurtleStats.builder().userId(userId).build();
                    return this.turtleStatsRepository.save(newStats);
                });
        stats.addPoints(points);
        stats.incrementPickup();
        log.info("거북이 포인트 적립 — userId={}, points={}, newLevel={}", userId, points, stats.getLevel());
        return stats;
    }

    /**
     * 누적 포인트 내림차순으로 상위 N 명의 거북이 통계를 조회한다.
     *
     * @param limit 조회 상한
     * @return 포인트 내림차순 거북이 통계 목록
     * @since 2026-05-11
     */
    public List<TurtleStats> findTopByPoints(final int limit) {
        return this.turtleStatsRepository.findByOrderByTotalPointsDesc(
                org.springframework.data.domain.PageRequest.of(0, Math.max(1, limit)));
    }

    /**
     * 사용자가 보유한 뱃지 ID 집합을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 사용자 보유 뱃지 Map (badgeId → UserBadge)
     * @since 2026-05-11
     */
    public Map<UUID, UserBadge> findOwnedBadgeMap(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.userBadgeRepository.findByUserIdOrderByAwardedAtDesc(userId)
                .stream()
                .collect(Collectors.toMap(UserBadge::getBadgeId, ub -> ub));
    }

    /**
     * BadgePolicy 5 축 평가로 달성 가능한 뱃지를 수여한다.
     *
     * <p>참여 신청 횟수 / QR 인증 횟수 / 연속 인증 일수(KST) / 누적 포인트 / 주최 보너스 횟수
     * 5 가지 축을 종합 평가한다. 이미 보유한 뱃지는 사전 조회 + UNIQUE race silent skip
     * 두 단계로 중복 수여를 방지한다.</p>
     *
     * <p>{@code ActivityLogService.record} 의 dedupKey=null 이라 BADGE_AWARDED ActivityLog
     * 자체는 중복 허용 (UNIQUE 제약 없음). 뱃지 중복 방지는 user_badges UNIQUE 가 담당한다.</p>
     *
     * @param userId      사용자 ID
     * @param totalPoints 현재 누적 포인트 (addPoints 직후 반환값 기준)
     * @param raidId      연관 레이드 ID (null 이면 레이드 무관 수여)
     * @return 새로 수여된 뱃지 목록 (race skip 포함 가능)
     * @since 2026-05-11
     */
    @Transactional
    public List<Badge> awardEligibleBadges(final UUID userId, final int totalPoints, final UUID raidId) {
        Objects.requireNonNull(userId, "userId must not be null");

        // 5 축 스냅샷 구성
        final long appliedCount = this.activityLogRepository
                .countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_APPLIED);
        final long verifiedCount = this.activityLogRepository
                .countByUserIdAndActivityType(userId, ActivityType.PARTICIPATION_VERIFIED);
        final int streakDays = this.calculateMaxVerifiedStreakDays(userId);
        final long hostBonusCount = this.activityLogRepository
                .countByUserIdAndActivityType(userId, ActivityType.HOST_BONUS_AWARDED);

        final BadgeProgressSnapshot snapshot = new BadgeProgressSnapshot(
                totalPoints, appliedCount, verifiedCount, streakDays, hostBonusCount);

        final List<String> eligibleCodes = this.badgePolicy.evaluateBadgesToAward(snapshot);
        if (eligibleCodes.isEmpty()) {
            return List.of();
        }

        // 코드 → Badge 단일 IN 쿼리 (N+1 방지)
        final Map<String, Badge> badgeByCode = this.badgeRepository.findByCodeIn(eligibleCodes)
                .stream()
                .collect(Collectors.toMap(Badge::getCode, Function.identity()));

        final List<UUID> candidateBadgeIds = badgeByCode.values().stream()
                .map(Badge::getId)
                .toList();

        if (candidateBadgeIds.isEmpty()) {
            return List.of();
        }

        // 사전 조회로 중복 수여 방지
        final Set<UUID> alreadyOwnedIds = this.userBadgeRepository
                .findByUserIdAndBadgeIdIn(userId, candidateBadgeIds)
                .stream()
                .map(UserBadge::getBadgeId)
                .collect(Collectors.toSet());

        final List<Badge> newBadges = eligibleCodes.stream()
                .map(badgeByCode::get)
                .filter(b -> b != null && !alreadyOwnedIds.contains(b.getId()))
                .toList();

        if (newBadges.isEmpty()) {
            return List.of();
        }

        final OffsetDateTime awardedAt = OffsetDateTime.now(this.systemClock);
        final List<Badge> awarded = new ArrayList<>();

        for (final Badge badge : newBadges) {
            final UserBadge userBadge = UserBadge.builder()
                    .id(this.uuidV7Generator.next())
                    .userId(userId)
                    .badgeId(badge.getId())
                    .raidId(raidId)
                    .build();
            try {
                this.userBadgeRepository.saveAndFlush(userBadge);
                this.eventPublisher.publish(new BadgeAwardedEvent(
                        userBadge.getId(), userId, badge.getId(), badge.getTitle(), awardedAt));
                this.activityLogService.record(
                        userId,
                        ActivityType.BADGE_AWARDED,
                        badge.getId(),
                        "뱃지 수여: " + badge.getCode(),
                        null,
                        0,
                        awardedAt);
                log.info("뱃지 수여 — userId={}, badgeCode={}, raidId={}", userId, badge.getCode(), raidId);
                awarded.add(badge);
            } catch (final DataIntegrityViolationException e) {
                // UNIQUE race: 다른 트랜잭션이 이미 같은 뱃지를 수여 완료
                log.info("뱃지 race 감지 silent skip — userId={}, badgeCode={}", userId, badge.getCode());
            }
        }

        return awarded;
    }

    /**
     * 시민 클린업 주최자 보너스를 지급한다 — raid 종료 후 정산 흐름의 진입점.
     *
     * <p>{@link PointPolicy#calculateCitizenHostBonus} 로 reward 를 계산한 뒤
     * {@code HOST_BONUS:{raidId}} dedupKey 로 {@link ActivityLogService#record} 를 호출한다.
     * record 반환값이 {@code false} 이면 동일 raid 에 대한 정산이 이미 적재된 것이므로
     * 즉시 return 하여 {@link #addPoints} / {@link #awardEligibleBadges} 의 재실행을
     * 차단한다 (중복 완료 이벤트 수신 시 포인트 재지급 방지).</p>
     *
     * <p>적재 성공 후에는 호스트 거북이에 reward 를 가산하고, 누적 포인트 기준으로
     * {@link #awardEligibleBadges} 를 호출하여 {@code FIRST_HOST} /
     * {@code MEETUP_LEADER} / {@code COMMUNITY_MAKER} 평가 chain 을 trigger 한다.</p>
     *
     * <p>CITIZEN 외 레이드, creator 가 null 인 경우는 보상 자체가 정의되지 않으므로 skip 한다.</p>
     *
     * @param raid          종료된 레이드 (raidType / creatorId 평가)
     * @param verifiedCount 종료 시점 VERIFIED 참여자 수
     * @since 2026-05-20
     */
    @Transactional
    public void awardCitizenHostBonus(final Raid raid, final int verifiedCount) {
        Objects.requireNonNull(raid, "raid must not be null");

        if (raid.getRaidType() != RaidType.CITIZEN || raid.getCreatorId() == null) {
            return;
        }

        final int reward = this.pointPolicy.calculateCitizenHostBonus(verifiedCount);
        if (reward <= 0) {
            return;
        }

        final UUID hostId = raid.getCreatorId();
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final boolean recorded = this.activityLogService.record(
                hostId,
                ActivityType.HOST_BONUS_AWARDED,
                raid.getId(),
                "시민 클린업 주최 보너스",
                "HOST_BONUS:" + raid.getId(),
                reward,
                now);
        if (!recorded) {
            log.info("주최 보너스 중복 적재 silent skip — raidId={}, hostId={}", raid.getId(), hostId);
            return;
        }

        final TurtleStats stats = this.addPoints(hostId, reward);
        this.awardEligibleBadges(hostId, stats.getTotalPoints(), raid.getId());

        log.info("시민 클린업 주최 보너스 지급 — raidId={}, hostId={}, reward={}, verifiedCount={}",
                raid.getId(), hostId, reward, verifiedCount);
    }

    /**
     * QR 인증 완료 기준 최대 연속 활동 일수를 계산한다 (KST 기준).
     *
     * <p>PARTICIPATION_VERIFIED 로그를 발생 일시 내림차순으로 조회한 후
     * unique-date 로 중복 제거하여 연속 일수를 누적한다.
     * 같은 날 여러 건은 1 일로 집계한다.</p>
     *
     * @param userId 사용자 ID
     * @return 최대 연속 인증 일수 (로그 없으면 0)
     */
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
