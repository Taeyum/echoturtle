package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.event.BadgeAwardedEvent;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 거북이 통계 서비스 — 포인트 적립, 통계 조회, 뱃지 보유 ID 조회를 담당한다.
 *
 * <p>포인트 적립 시 Pessimistic Lock({@link TurtleStatsRepository#findByIdForUpdate})으로
 * 동시 업데이트를 제어하고 {@code @Version} Optimistic Lock 으로 이중 보호한다.</p>
 *
 * <p>뱃지 수여 시 {@link EngagementEventPublisher}를 통해 {@link BadgeAwardedEvent}를 Outbox 에 저장한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TurtleStatsService {

    private final TurtleStatsRepository turtleStatsRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final UuidV7Generator uuidV7Generator;
    private final EngagementEventPublisher eventPublisher;
    private final Clock systemClock;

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
     * 포인트 임계값 기반으로 달성 가능한 뱃지를 수여한다.
     *
     * <p>이미 보유한 뱃지는 수여하지 않는다 (DB UNIQUE 제약 + 중복 방지 조회).
     * 새로 달성한 뱃지만 DB 에 저장한다.</p>
     *
     * @param userId      사용자 ID
     * @param totalPoints 현재 누적 포인트
     * @param raidId      연관 레이드 ID (null 이면 레이드 무관 수여)
     * @return 새로 수여된 뱃지 목록
     * @throws BusinessException 사용자를 찾을 수 없는 경우 (ENG_PART_004)
     * @since 2026-05-11
     */
    @Transactional
    public List<Badge> awardEligibleBadges(final UUID userId, final int totalPoints, final UUID raidId) {
        Objects.requireNonNull(userId, "userId must not be null");

        final List<Badge> allBadges = this.badgeRepository.findAllByOrderByPointThresholdAsc();
        final List<UUID> eligibleBadgeIds = allBadges.stream()
                .filter(b -> b.getPointThreshold() != null && b.getPointThreshold() <= totalPoints)
                .map(Badge::getId)
                .toList();

        if (eligibleBadgeIds.isEmpty()) {
            return List.of();
        }

        final List<UserBadge> alreadyOwned = this.userBadgeRepository
                .findByUserIdAndBadgeIdIn(userId, eligibleBadgeIds);
        final java.util.Set<UUID> ownedIds = alreadyOwned.stream()
                .map(UserBadge::getBadgeId)
                .collect(Collectors.toSet());

        final List<Badge> newBadges = allBadges.stream()
                .filter(b -> eligibleBadgeIds.contains(b.getId()) && !ownedIds.contains(b.getId()))
                .toList();

        if (newBadges.isEmpty()) {
            return List.of();
        }

        final OffsetDateTime awardedAt = OffsetDateTime.now(this.systemClock);
        for (final Badge badge : newBadges) {
            final UserBadge userBadge = UserBadge.builder()
                    .id(this.uuidV7Generator.next())
                    .userId(userId)
                    .badgeId(badge.getId())
                    .raidId(raidId)
                    .build();
            this.userBadgeRepository.save(userBadge);
            this.eventPublisher.publish(new BadgeAwardedEvent(
                    userBadge.getId(), userId, badge.getId(), badge.getTitle(), awardedAt));
            log.info("뱃지 수여 — userId={}, badgeCode={}, raidId={}", userId, badge.getCode(), raidId);
        }
        return newBadges;
    }
}
