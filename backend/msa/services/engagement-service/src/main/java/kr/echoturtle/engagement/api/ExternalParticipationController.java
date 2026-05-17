package kr.echoturtle.engagement.api;

import jakarta.validation.Valid;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.QrVerifyRequest;
import kr.echoturtle.engagement.api.dto.UnifiedParticipationResponse;
import kr.echoturtle.engagement.application.ParticipationLookupService;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.application.dto.ShareCardResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 참여 외부 path 엔드포인트를 제공한다.
 *
 * <p>raid context ({@code /api/v1/raids/{raidId}/participations/**}) 와 달리
 * 참여 ID 를 직접 path variable 로 받는 외부 접근 경로를 담당한다.
 * 공유 카드 endpoint 는 {@code permitAll} 로 인증 없이 접근 가능하다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/participations")
@RequiredArgsConstructor
public class ExternalParticipationController {

    private final ParticipationLookupService participationLookupService;
    private final ParticipationService participationService;

    /**
     * 참여 단건을 조회한다.
     *
     * <p>본인 또는 해당 레이드 creator 만 조회할 수 있다.</p>
     *
     * @param participationId 참여 ID
     * @param principal       인증된 사용자 principal
     * @return 참여 통합 응답 DTO (200 OK)
     * @since 2026-05-17
     */
    @GetMapping("/{participationId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<UnifiedParticipationResponse> getParticipation(
            @PathVariable final UUID participationId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final UnifiedParticipationResponse response =
                this.participationLookupService.findById(participationId, principal.userId());
        return ResponseEntity.ok(response);
    }

    /**
     * 참여를 삭제한다 — 본인만 취소 가능.
     *
     * <p>APPLIED 또는 VERIFIED 상태만 취소할 수 있다.
     * COMPLETED 또는 CANCELLED 상태이면 {@code 422 Unprocessable Entity} 를 반환한다.</p>
     *
     * @param participationId 참여 ID
     * @param principal       인증된 사용자 principal
     * @return 204 No Content
     * @since 2026-05-17
     */
    @DeleteMapping("/{participationId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> deleteParticipation(
            @PathVariable final UUID participationId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.participationService.cancel(participationId, principal.userId());
        return ResponseEntity.noContent().build();
    }

    /**
     * raw QR 토큰으로 참여를 인증한다 — APPLIED → VERIFIED 전이.
     *
     * <p>클라이언트가 QR 코드를 스캔하여 획득한 raw 토큰을 제출하면
     * SHA-256 hash 로 변환하여 레이드의 {@code active_qr_token_hash} 와 비교한다.
     * 불일치 시 400 ProblemDetail (ENG_021) 을 반환한다.</p>
     *
     * @param participationId 참여 ID
     * @param principal       인증된 사용자 principal
     * @param request         raw QR 토큰 요청 DTO
     * @return 인증된 참여 응답 DTO (200 OK)
     * @since 2026-05-17
     */
    @PatchMapping("/{participationId}/verify")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<UnifiedParticipationResponse> verifyParticipation(
            @PathVariable final UUID participationId,
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final QrVerifyRequest request) {
        this.participationService.verifyByRawToken(
                participationId,
                principal.userId(),
                request.qrToken());
        final UnifiedParticipationResponse response = this.participationLookupService.findById(
                participationId, principal.userId());
        return ResponseEntity.ok(response);
    }

    /**
     * 참여 공유 카드 정보를 조회한다 — 인증 없이 공개 접근 가능.
     *
     * <p>프론트엔드가 SNS 공유용 카드를 렌더링할 때 사용한다.
     * {@link SecurityConfig} 에서 이 endpoint 를 {@code permitAll} 로 허용한다.</p>
     *
     * @param participationId 참여 ID
     * @return 공유 카드 응답 DTO (200 OK)
     * @since 2026-05-17
     */
    @GetMapping("/{participationId}/share-card")
    public ResponseEntity<ShareCardResponse> getShareCard(
            @PathVariable final UUID participationId) {
        final ShareCardResponse response = this.participationLookupService.findShareCard(participationId);
        return ResponseEntity.ok(response);
    }
}
