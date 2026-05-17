package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.ParticipationResponse;
import kr.echoturtle.engagement.application.ParticipationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 참여 이력 alias 엔드포인트를 제공한다.
 *
 * <p>{@code GET /api/v1/users/me/participations} 는 {@code /api/v1/participations/my} 의
 * alias 경로이다. 프론트엔드가 사용자 리소스 중심 경로를 사용할 수 있도록 제공한다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/users/me/participations")
@RequiredArgsConstructor
public class UserParticipationAliasController {

    private final ParticipationService participationService;

    /**
     * 내 참여 이력 목록을 페이지 조회한다 — 인증 필수.
     *
     * <p>{@code GET /api/v1/participations/my} 와 동일한 결과를 반환하는 alias 이다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param pageable  페이지 설정 (기본 size=20)
     * @return 참여 이력 페이지
     * @since 2026-05-17
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Page<ParticipationResponse.Detail>> listMyParticipations(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<ParticipationResponse.Detail> page =
                this.participationService.findByUserId(principal.userId(), pageable)
                        .map(ParticipationResponse.Detail::from);
        return ResponseEntity.ok(page);
    }
}
