package kr.echoturtle.engagement.api;

import jakarta.validation.Valid;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.ParticipationRequest;
import kr.echoturtle.engagement.api.dto.ParticipationResponse;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 참여 신청/인증/취소 엔드포인트를 제공한다.
 *
 * <p>내 참여 이력 조회({@code GET /api/v1/participations/my})는
 * {@link MyParticipationController} 로 분리되었다.</p>
 *
 * @since 2026-05-11
 */
@RestController
@RequestMapping("/api/v1/raids/{raidId}/participations")
@RequiredArgsConstructor
public class ParticipationController {

    private final ParticipationService participationService;

    /**
     * 레이드 참여를 신청한다.
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 생성된 참여 응답 (201 Created)
     * @since 2026-05-11
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<ParticipationResponse.Detail> apply(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final ActorState actorState = ActorState.fromAccountState(principal.accountState());
        final EngagementParticipation participation = this.participationService.apply(
                raidId,
                principal.userId(),
                actorState
        );
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + raidId + "/participations/" + participation.getId()))
                .body(ParticipationResponse.Detail.from(participation));
    }

    /**
     * QR 코드를 검증하여 참여를 인증 처리한다 — APPLIED → VERIFIED 전이.
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @param request   QR 토큰 해시를 담은 요청 DTO
     * @return 인증된 참여 응답
     * @since 2026-05-11
     */
    @PostMapping("/verify")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<ParticipationResponse.Detail> verifyParticipation(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final ParticipationRequest.Verify request) {
        final EngagementParticipation participation = this.participationService.markVerified(
                raidId,
                principal.userId(),
                request.qrTokenHash(),
                OffsetDateTime.now()
        );
        return ResponseEntity.ok(ParticipationResponse.Detail.from(participation));
    }

    /**
     * 레이드의 VERIFIED 참여를 모두 COMPLETED 로 전이한다 — ADMIN/SUPER_ADMIN 전용.
     *
     * @param raidId 레이드 ID
     * @return 204 No Content
     * @since 2026-05-11
     */
    @PostMapping("/complete-all")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> completeAll(@PathVariable final UUID raidId) {
        this.participationService.completeAllVerified(raidId);
        return ResponseEntity.noContent().build();
    }

    /**
     * 참여를 취소한다.
     *
     * @param raidId          레이드 ID
     * @param participationId 참여 ID
     * @param principal       인증된 사용자 principal
     * @return 204 No Content
     * @since 2026-05-11
     */
    @DeleteMapping("/{participationId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> cancel(
            @PathVariable final UUID raidId,
            @PathVariable final UUID participationId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.participationService.cancel(participationId, principal.userId());
        return ResponseEntity.noContent().build();
    }
}
