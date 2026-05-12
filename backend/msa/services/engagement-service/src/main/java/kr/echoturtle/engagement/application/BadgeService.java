package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.UserBadge;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 뱃지 마스터 목록 조회 및 사용자 보유 뱃지 통합 조회 서비스.
 *
 * <p>사용자 인증 없이 접근 가능한 전체 뱃지 마스터 목록과,
 * 인증된 사용자의 보유 여부를 조합한 목록을 반환한다.</p>
 *
 * @since 2026-05-11
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BadgeService {

    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;

    /**
     * 전체 뱃지 마스터 목록을 포인트 임계값 오름차순으로 조회한다.
     *
     * <p>사용자 보유 여부가 필요하면 {@link #getAllWithOwnership(UUID)}을 사용한다.</p>
     *
     * @return 뱃지 목록
     * @since 2026-05-11
     */
    public List<Badge> getAll() {
        return this.badgeRepository.findAllByOrderByPointThresholdAsc();
    }

    /**
     * 전체 뱃지 마스터 목록과 사용자 보유 현황을 조합하여 반환한다.
     *
     * <p>userId 가 null 이면 모든 {@link BadgeWithOwnership}의 userBadge 가 null 인 목록을 반환한다.</p>
     *
     * @param userId 사용자 ID (null 이면 보유 정보 없음)
     * @return 뱃지 + 보유 정보 페어 목록
     * @since 2026-05-11
     */
    public List<BadgeWithOwnership> getAllWithOwnership(final UUID userId) {
        final List<Badge> badges = this.badgeRepository.findAllByOrderByPointThresholdAsc();
        if (userId == null) {
            return badges.stream()
                    .map(b -> new BadgeWithOwnership(b, null))
                    .toList();
        }
        final Map<UUID, UserBadge> ownedMap = this.userBadgeRepository
                .findByUserIdOrderByAwardedAtDesc(userId)
                .stream()
                .collect(Collectors.toMap(UserBadge::getBadgeId, ub -> ub));
        return badges.stream()
                .map(b -> new BadgeWithOwnership(b, ownedMap.get(b.getId())))
                .toList();
    }

    /**
     * 뱃지 엔티티와 사용자 보유 정보를 묶는 페어 레코드.
     *
     * @param badge     뱃지 엔티티
     * @param userBadge 사용자 보유 뱃지 (미보유이면 null)
     * @since 2026-05-11
     */
    public record BadgeWithOwnership(Badge badge, /* @Nullable */ UserBadge userBadge) {}
}
