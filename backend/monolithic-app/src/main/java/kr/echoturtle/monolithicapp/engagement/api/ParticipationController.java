package kr.echoturtle.monolithicapp.engagement.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.AuthenticatedActor;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.dto.ShareCardResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 참여 관리 컨트롤러 — 조회/QR 인증/취소/공유 카드 엔드포인트.
 *
 * <p>참여 신청은 {@link RaidParticipationController}가 담당한다.
 * share-card 엔드포인트는 SecurityConfig에서 {@code permitAll}로 등록되어 있다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/participations")
@RequiredArgsConstructor
public class ParticipationController {

    private final ParticipationService participationService;

    /**
     * 참여 정보를 단건 조회한다.
     *
     * @param participationId 조회 대상 참여의 UUID (존재하지 않으면 ENG_006)
     * @return 참여 응답 DTO
     * @throws BusinessException 참여 미존재 (ENG_006)
     * @since 2026-04-23
     */
    @GetMapping("/{participationId}")
    public ParticipationResponse getOne(@PathVariable final UUID participationId) {
        return this.participationService.findById(participationId);
    }

    /**
     * QR 토큰으로 참여를 인증 처리한다.
     *
     * @param participationId 인증할 참여의 UUID
     * @param req             QR 인증 요청 DTO (qrToken)
     * @return 인증된 참여 응답 DTO
     * @throws BusinessException 참여 미존재(ENG_006), QR 토큰 재사용(ENG_007)
     * @since 2026-04-23
     */
    @PatchMapping("/{participationId}/verify")
    public ParticipationResponse verify(
            @PathVariable final UUID participationId,
            @Valid @RequestBody final QrVerifyRequest req,
            @AuthenticationPrincipal final Object principal) {
        final UUID actorId = switch (principal) {
            case AuthenticatedActor actor -> actor.userId();
            case null -> throw new AccessDeniedException("인증 정보가 없습니다.");
            default -> throw new AccessDeniedException("지원하지 않는 principal 타입입니다: "
                    + principal.getClass().getSimpleName());
        };
        return this.participationService.verify(participationId, req, actorId);
    }

    /**
     * 참여를 취소한다 — 본인만 가능하며, COMPLETED 상태는 취소 불가하다.
     *
     * @param participationId 취소할 참여의 UUID
     * @param principal       JWT에서 추출된 사용자 principal
     * @throws BusinessException 참여 미존재(ENG_006), 권한 없음(ENG_003), 이미 완료된 참여(ENG_010)
     * @since 2026-04-23
     */
    @DeleteMapping("/{participationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(
            @PathVariable final UUID participationId,
            @AuthenticationPrincipal final AuthenticatedActor principal) {
        this.participationService.cancel(participationId, principal.userId());
    }

    /**
     * 참여 공유 카드를 조회한다 — 비회원도 접근 가능하다.
     *
     * @param participationId 참여 ID
     * @return 공유 카드 응답 DTO
     * @throws BusinessException 참여 미존재(ENG_006)
     * @since 2026-04-23
     */
    @GetMapping("/{participationId}/share-card")
    public ShareCardResponse shareCard(@PathVariable final UUID participationId) {
        return this.participationService.getShareCard(participationId);
    }
}
