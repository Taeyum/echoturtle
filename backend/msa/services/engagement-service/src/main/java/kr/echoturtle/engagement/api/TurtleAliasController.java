package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.api.dto.TurtleActivityResponse;
import kr.echoturtle.engagement.api.dto.TurtleStatsResponse;
import kr.echoturtle.engagement.application.ActivityLogService;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.BadgeService.BadgeWithOwnership;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.ActivityLog;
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
 * {@code /api/v1/turtles/me} 경로 alias 컨트롤러.
 *
 * <p>monolithic-app 의 {@code TurtleController} 와 동일한 경로를 engagement-service 에 제공하여
 * frontend 가 서비스 이전 전후 동일 경로로 호출할 수 있게 한다.</p>
 *
 * <p>내 거북이 통계({@code /me})와 내 뱃지({@code /me/badges})는 기존 application service 를 재호출하여
 * 응답 schema 를 기존 endpoint ({@code /turtle-stats/me}, {@code /badges/me})와 byte-equal 로 유지한다.</p>
 *
 * <p>활동 이력({@code /me/activities})은 {@link ActivityLogService} 의 UUIDv7 cursor
 * 페이지네이션으로 실 데이터를 반환한다.</p>
 *
 * @since 2026-05-18
 */
@Validated
@RestController
@RequestMapping("/api/v1/turtles/me")
@RequiredArgsConstructor
public class TurtleAliasController {

    private final TurtleStatsService turtleStatsService;
    private final BadgeService badgeService;
    private final ActivityLogService activityLogService;

    /**
     * 내 거북이 통계를 조회한다 — {@code /api/v1/turtle-stats/me} alias.
     *
     * <p>응답 schema 는 {@link TurtleStatsController#getMyStats} 와 byte-equal 이다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @return 내 거북이 통계 응답
     * @since 2026-05-18
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<TurtleStatsResponse.Detail> getMyStats(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final TurtleStats stats = this.turtleStatsService.findByUserId(principal.userId());
        return ResponseEntity.ok(TurtleStatsResponse.Detail.from(stats));
    }

    /**
     * 내 활동 이력을 cursor 페이지네이션으로 조회한다.
     *
     * <p>{@link ActivityLogService#getMyActivities} 를 호출하여 UUIDv7 {@code id DESC}
     * 정렬의 최근 활동을 페이지로 반환한다. {@code limit} 은 1~100 범위로 보정되며
     * {@code cursor} 는 이전 페이지 마지막 항목의 UUIDv7 id 이다. 첫 페이지 요청이면
     * {@code cursor} 를 생략한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param cursor    이전 페이지 마지막 항목 ID (UUIDv7, 첫 페이지 요청 시 생략)
     * @param limit     페이지당 최대 건수 (1~100, 기본 20)
     * @return 활동 이력 cursor 응답
     * @since 2026-05-18
     */
    @GetMapping("/activities")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<TurtleActivityResponse.Page> getMyActivities(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(value = "cursor", required = false) final UUID cursor,
            @RequestParam(value = "limit", defaultValue = "20") @Min(1) @Max(100) final int limit) {
        final ActivityLogService.Page page = this.activityLogService.getMyActivities(principal.userId(), cursor, limit);
        final List<TurtleActivityResponse.Item> items = page.items().stream()
                .map(TurtleAliasController::toItem)
                .toList();
        return ResponseEntity.ok(new TurtleActivityResponse.Page(items, page.nextCursor(), page.hasNext()));
    }

    private static TurtleActivityResponse.Item toItem(final ActivityLog log) {
        return new TurtleActivityResponse.Item(
                log.getId(),
                log.getActivityType().name(),
                log.getRefId(),
                log.getEarnedPoints(),
                log.getDescription(),
                log.getOccurredAt()
        );
    }

    /**
     * 내가 보유한 뱃지 목록을 조회한다 — {@code /api/v1/badges/me} alias.
     *
     * <p>응답 schema 는 {@link BadgeController#getMyBadges} 와 byte-equal 이다.
     * 미획득 뱃지는 포함하지 않으며 {@code owned=true} 항목만 반환한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @return 보유 뱃지 목록 응답
     * @since 2026-05-18
     */
    @GetMapping("/badges")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<List<BadgeResponse.Item>> getMyBadges(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final List<BadgeWithOwnership> pairs = this.badgeService.getAllWithOwnership(principal.userId());
        final List<BadgeResponse.Item> items = pairs.stream()
                .filter(p -> p.userBadge() != null)
                .map(p -> BadgeResponse.Item.of(p.badge(), p.userBadge(), true))
                .toList();
        return ResponseEntity.ok(items);
    }
}
