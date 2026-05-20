package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.MyParticipationResponse;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.application.query.MyParticipationView;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * monolithic-app 호환 path alias 컨트롤러.
 *
 * <p>{@code GET /api/v1/users/me/participations} 경로는 monolithic-app 의 동일 path 와
 * byte-equal 응답을 보장한다. 내부 구현은 {@link MyParticipationController} 의
 * {@code /api/v1/participations/my} 와 완전히 동일한 application service 를 호출한다.</p>
 *
 * <p>frontend 가 monolithic path 로 호출하는 경우에도 engagement-service 가
 * cross-service hop 없이 직접 응답하여 결합도를 최소화한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UsersMeParticipationsAliasController {

    private final ParticipationService participationService;

    /**
     * 내 참여 이력 목록을 페이지 조회한다 — monolithic-app path alias.
     *
     * <p>{@code /api/v1/participations/my} 와 동일한 서비스 로직을 호출하여
     * byte-equal 응답을 반환한다. 인증이 필수이며, USER·ADMIN·SUPER_ADMIN 역할을 허용한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param pageable  페이지 설정 (기본 size=20)
     * @return 참여 이력 페이지
     * @since 2026-05-18
     */
    @GetMapping("/participations")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Page<MyParticipationResponse>> listMyParticipations(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(value = "participationStatus", required = false) final ParticipationStatus participationStatus,
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<MyParticipationView> page = this.participationService.findMyParticipations(
                principal.userId(), participationStatus, pageable);
        return ResponseEntity.ok(page.map(MyParticipationResponseMapper::toResponse));
    }
}
