package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.AuthenticatedActor;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * 레이드별 참여 신청 컨트롤러.
 *
 * <p>레이드 컨텍스트에서 참여를 신청하는 단일 엔드포인트를 담당한다.
 * 참여 단건 조회/QR 인증/취소/공유 카드는 {@link ParticipationController}가 처리한다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/raids/{raidId}/participations")
@RequiredArgsConstructor
public class RaidParticipationController {

    private final ParticipationService participationService;

    /**
     * 레이드 참여를 신청한다 — 인증된 사용자(회원/게스트) 모두 가능하다.
     *
     * <p>BR-RAID-007: 참여 시점의 {@code accountState}를 snapshot으로 저장한다.
     * {@link UserPrincipal} 또는 {@link GuestPrincipal} 중 하나가 주입되며,
     * null이거나 알 수 없는 타입이면 {@link AccessDeniedException}을 던진다.</p>
     *
     * @param raidId    참여할 레이드 ID
     * @param principal SecurityContext에서 주입된 인증 행위자 (UserPrincipal 또는 GuestPrincipal)
     * @return 201 Created + 생성된 참여 응답
     * @throws AccessDeniedException principal이 null이거나 알 수 없는 타입인 경우
     * @since 2026-04-23
     */
    @PostMapping
    public ResponseEntity<ParticipationResponse> apply(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final Object principal) {
        final UUID userId = switch (principal) {
            case AuthenticatedActor actor -> actor.userId();
            case null -> throw new AccessDeniedException("인증 정보가 없습니다.");
            default -> throw new AccessDeniedException("지원하지 않는 principal 타입입니다: "
                    + principal.getClass().getSimpleName());
        };
        final ParticipationResponse res = this.participationService.apply(raidId, userId);
        return ResponseEntity
                .created(URI.create("/api/v1/participations/" + res.id()))
                .body(res);
    }
}
