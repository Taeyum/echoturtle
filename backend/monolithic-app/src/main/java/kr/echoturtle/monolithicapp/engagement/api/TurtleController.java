package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.TurtleStatsService;
import kr.echoturtle.monolithicapp.engagement.dto.ActivityLogCursorResponse;
import kr.echoturtle.monolithicapp.engagement.dto.BadgeResponse;
import kr.echoturtle.monolithicapp.engagement.dto.TurtleStatsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 내 거북이 관련 REST 컨트롤러 — 인증 필수.
 *
 * <p>모든 엔드포인트는 JWT 인증 후 {@link UserPrincipal}에서 {@code userId}를 추출하여 처리한다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/turtles/me")
@RequiredArgsConstructor
public class TurtleController {

    private final TurtleStatsService turtleStatsService;

    /**
     * 내 거북이 프로필(레벨, exp, 누적 수거 횟수, 누적 포인트)을 조회한다.
     *
     * @param principal 인증된 사용자 principal
     * @return 거북이 통계 응답 DTO
     * @since 2026-04-23
     */
    @GetMapping
    public TurtleStatsResponse getMe(@AuthenticationPrincipal final UserPrincipal principal) {
        return this.turtleStatsService.getMe(principal.userId());
    }

    /**
     * 내 활동 기록을 UUIDv7 cursor 페이지로 조회한다.
     *
     * <p>{@code cursor}가 없으면 첫 페이지를 반환한다.
     * {@code limit}은 1~100 범위로 보정된다 (기본값 20).</p>
     *
     * @param principal 인증된 사용자 principal
     * @param cursor    이전 페이지 마지막 로그 ID (UUIDv7, 첫 페이지 요청 시 생략)
     * @param limit     페이지당 최대 건수 (기본값 20)
     * @return 활동 기록 cursor 응답 DTO
     * @since 2026-04-23
     */
    @GetMapping("/activities")
    public ActivityLogCursorResponse getActivities(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(value = "cursor", required = false) final UUID cursor,
            @RequestParam(value = "limit", defaultValue = "20") final int limit) {
        return this.turtleStatsService.getMyActivities(principal.userId(), cursor, limit);
    }

    /**
     * 내 뱃지 목록을 조회한다 — 미획득 뱃지도 {@code owned=false}로 포함한다.
     *
     * @param principal 인증된 사용자 principal
     * @return 뱃지 응답 DTO 목록 (전체 마스터 + owned 여부)
     * @since 2026-04-23
     */
    @GetMapping("/badges")
    public List<BadgeResponse> getBadges(@AuthenticationPrincipal final UserPrincipal principal) {
        return this.turtleStatsService.getMyBadges(principal.userId());
    }
}
