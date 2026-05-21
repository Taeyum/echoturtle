package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.ActivityLogResponse;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.api.dto.TurtleStatsResponse;
import kr.echoturtle.engagement.application.ActivityLogQueryService;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.BadgeService.BadgeWithOwnership;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.TurtleStats;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 내 거북이 정보 통합 엔드포인트를 제공한다.
 *
 * <p>내 통계, 활동 로그, 뱃지 정보를 단일 경로 {@code /api/v1/turtles/me} 아래에 통합한다.
 * 모든 엔드포인트는 인증을 요구한다.</p>
 *
 * @since 2026-05-17
 */
@Validated
@RestController
@RequestMapping("/api/v1/turtles/me")
@RequiredArgsConstructor
public class TurtleMeController {

    private final TurtleStatsService turtleStatsService;
    private final ActivityLogQueryService activityLogQueryService;
    private final BadgeService badgeService;

    /**
     * 내 거북이 통계를 조회한다 — 인증 필수.
     *
     * @param principal 인증된 사용자 principal
     * @return 내 거북이 통계 응답
     * @since 2026-05-17
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<TurtleStatsResponse.Detail> getMyStats(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final TurtleStats stats = this.turtleStatsService.findByUserId(principal.userId());
        return ResponseEntity.ok(TurtleStatsResponse.Detail.from(stats));
    }

    /**
     * 내 활동 로그를 cursor pagination 으로 조회한다 — 인증 필수.
     *
     * <p>cursor 가 없으면 최신부터, cursor 가 있으면 해당 id 이전 항목부터 조회한다.
     * nextCursor 가 null 이면 마지막 페이지이다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param cursor    cursor ID (null 이면 처음부터)
     * @param size      페이지 크기 (1~100, 기본 20)
     * @return 활동 로그 cursor pagination 응답
     * @since 2026-05-17
     */
    @GetMapping("/activities")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<ActivityLogResponse.Cursor> getMyActivities(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(required = false) final UUID cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) final int size) {
        final ActivityLogResponse.Cursor response = this.activityLogQueryService
                .findByUserId(principal.userId(), cursor, size);
        return ResponseEntity.ok(response);
    }

    /**
     * 내가 보유한 뱃지 목록을 조회한다 — 인증 필수.
     *
     * @param principal 인증된 사용자 principal
     * @return 보유 뱃지 목록 응답
     * @since 2026-05-17
     */
    @GetMapping("/badges")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<List<BadgeResponse.Item>> getMyBadges(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final List<BadgeWithOwnership> pairs = this.badgeService
                .getAllWithOwnership(principal.userId());
        final List<BadgeResponse.Item> items = pairs.stream()
                .filter(p -> p.userBadge() != null)
                .map(p -> BadgeResponse.Item.of(p.badge(), p.userBadge(), true))
                .toList();
        return ResponseEntity.ok(items);
    }
}
