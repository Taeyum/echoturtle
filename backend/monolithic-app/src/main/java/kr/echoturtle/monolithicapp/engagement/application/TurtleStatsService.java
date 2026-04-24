package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.dto.ActivityLogCursorResponse;
import kr.echoturtle.monolithicapp.engagement.dto.BadgeResponse;
import kr.echoturtle.monolithicapp.engagement.dto.TurtleStatsResponse;
import kr.echoturtle.monolithicapp.engagement.domain.UserBadge;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 거북이 통계 / 활동 기록 / 뱃지 조회 서비스.
 *
 * <p>읽기 전용 트랜잭션({@code readOnly=true})으로 동작한다.
 * 포인트·뱃지 적립 쓰기 연산은 {@link TurtleStatsWriter}에 위임한다.</p>
 *
 * <p>cursor 페이지네이션 표준: limit+1 조회 후 {@code hasNext} 판정,
 * 초과분을 제거하고 마지막 항목의 UUIDv7을 {@code nextCursor}로 반환한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TurtleStatsService {

    private final TurtleRepository turtleRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final BadgeRepository badgeRepository;

    /**
     * 내 거북이 프로필을 조회한다.
     *
     * <p>거북이 엔티티가 존재하지 않는 경우 메모리상 기본값 인스턴스를 생성해 응답한다
     * (DB INSERT는 첫 보상 정산 시 발생한다).</p>
     *
     * @param userId 사용자 ID
     * @return 거북이 통계 응답 DTO
     * @since 2026-04-23
     */
    public TurtleStatsResponse getMe(final UUID userId) {
        Turtle turtle = this.turtleRepository.findById(userId)
                .orElseGet(() -> Turtle.builder().userId(userId).build());
        return TurtleStatsResponse.from(turtle);
    }

    /**
     * 내 활동 기록을 UUIDv7 cursor 페이지로 조회한다.
     *
     * <p>limit 범위: 1~100 (입력값이 범위를 벗어나면 보정한다).
     * cursor가 null이면 첫 페이지 조회, non-null이면 해당 cursor 이전 로그를 조회한다.</p>
     *
     * @param userId 사용자 ID
     * @param cursor 이전 페이지 마지막 로그 ID (UUIDv7, 첫 페이지 요청 시 null)
     * @param limit  페이지당 최대 건수 (1~100)
     * @return 활동 기록 cursor 응답 DTO
     * @since 2026-04-23
     */
    public ActivityLogCursorResponse getMyActivities(final UUID userId, final UUID cursor, final int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        Limit fetchLimit = Limit.of(safeLimit + 1);

        List<ActivityLog> raw = (cursor == null)
                ? this.activityLogRepository.findByUserIdOrderByIdDesc(userId, fetchLimit)
                : this.activityLogRepository.findByUserIdAndIdLessThanOrderByIdDesc(userId, cursor, fetchLimit);

        boolean hasNext = raw.size() > safeLimit;
        List<ActivityLog> truncated = hasNext ? raw.subList(0, safeLimit) : raw;
        UUID nextCursor = hasNext ? truncated.get(truncated.size() - 1).getId() : null;

        List<ActivityLogCursorResponse.Entry> entries = truncated.stream()
                .map(ActivityLogCursorResponse.Entry::from)
                .toList();

        return new ActivityLogCursorResponse(entries, nextCursor, hasNext);
    }

    /**
     * 내 뱃지 목록을 조회한다 — 미획득 뱃지도 {@code owned=false}로 포함한다.
     *
     * <p>전체 뱃지 마스터를 {@code pointThreshold} 오름차순으로 조회한 뒤
     * 사용자 보유 뱃지 Map과 조합하여 {@code owned / awardedAt}을 채운다.</p>
     *
     * @param userId 사용자 ID
     * @return 뱃지 응답 DTO 목록 (전체 마스터 + owned 여부)
     * @since 2026-04-23
     */
    public List<BadgeResponse> getMyBadges(final UUID userId) {
        Map<UUID, UserBadge> ownedMap = this.userBadgeRepository
                .findByUserIdOrderByAwardedAtDesc(userId)
                .stream()
                .collect(Collectors.toMap(UserBadge::getBadgeId, ub -> ub));

        return this.badgeRepository.findAllByOrderByPointThresholdAsc()
                .stream()
                .map(badge -> BadgeResponse.of(badge, ownedMap.get(badge.getId())))
                .toList();
    }
}
