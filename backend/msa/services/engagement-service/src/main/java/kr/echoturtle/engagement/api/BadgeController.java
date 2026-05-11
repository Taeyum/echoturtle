package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.BadgeService.BadgeWithOwnership;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 뱃지 마스터 조회 및 내 보유 뱃지 조회 엔드포인트를 제공한다.
 *
 * <p>비인증 사용자는 전체 뱃지 목록을 조회할 수 있으며, owned 필드는 null 이다.
 * 인증된 사용자는 owned 필드를 포함한 목록을 받는다.</p>
 *
 * @since 2026-05-11
 */
@RestController
@RequestMapping("/api/v1/badges")
@RequiredArgsConstructor
public class BadgeController {

    private final BadgeService badgeService;

    /**
     * 전체 뱃지 목록을 조회한다.
     *
     * <p>인증된 사용자는 보유 여부(owned)가 포함된 목록을, 비인증 사용자는 owned=null 목록을 받는다.</p>
     *
     * @param principal 인증된 사용자 principal (비인증이면 null)
     * @return 뱃지 목록 응답
     * @since 2026-05-11
     */
    @GetMapping
    public ResponseEntity<List<BadgeResponse.Item>> getAllBadges(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final boolean authenticated = principal != null;
        final List<BadgeWithOwnership> pairs = this.badgeService.getAllWithOwnership(
                authenticated ? principal.userId() : null
        );
        final List<BadgeResponse.Item> items = pairs.stream()
                .map(p -> BadgeResponse.Item.of(p.badge(), p.userBadge(), authenticated))
                .toList();
        return ResponseEntity.ok(items);
    }

    /**
     * 내가 보유한 뱃지 목록만 조회한다 — 인증 필수.
     *
     * @param principal 인증된 사용자 principal
     * @return 보유 뱃지 목록 응답
     * @since 2026-05-11
     */
    @GetMapping("/me")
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
