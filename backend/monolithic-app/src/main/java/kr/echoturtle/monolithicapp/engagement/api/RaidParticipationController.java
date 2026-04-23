package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
     * 레이드 참여를 신청한다 — 인증된 사용자만 가능하다.
     *
     * <p>BR-RAID-007: 참여 시점의 {@code accountState}를 snapshot으로 저장한다.</p>
     *
     * @param raidId    참여할 레이드 ID
     * @param principal JWT에서 추출된 사용자 principal
     * @return 201 Created + 생성된 참여 응답
     * @since 2026-04-23
     */
    @PostMapping
    public ResponseEntity<ParticipationResponse> apply(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final ParticipationResponse res = this.participationService.apply(raidId, principal.userId());
        return ResponseEntity
                .created(URI.create("/api/v1/participations/" + res.id()))
                .body(res);
    }
}
