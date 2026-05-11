package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 뱃지 마스터 목록 조회 서비스 — 공개 엔드포인트용.
 *
 * <p>사용자 인증 없이 접근 가능한 전체 뱃지 마스터 목록을 반환한다.</p>
 *
 * @since 2026-05-11
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BadgeService {

    private final BadgeRepository badgeRepository;

    /**
     * 전체 뱃지 마스터 목록을 포인트 임계값 오름차순으로 조회한다.
     *
     * <p>사용자 보유 여부는 포함하지 않는다. 인증된 사용자의 뱃지 보유 여부는
     * {@link TurtleStatsService#findAllBadgesWithOwnership}을 사용한다.</p>
     *
     * @return 뱃지 목록
     * @since 2026-05-11
     */
    public List<Badge> getAll() {
        return this.badgeRepository.findAllByOrderByPointThresholdAsc();
    }
}
