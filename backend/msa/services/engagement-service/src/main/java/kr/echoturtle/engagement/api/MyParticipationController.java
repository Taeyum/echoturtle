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
 * 내 참여 이력 조회 엔드포인트를 제공한다.
 *
 * <p>레이드 컨텍스트에 종속되지 않는 사용자 자신의 참여 이력 조회를
 * {@link ParticipationController} 에서 분리하여 {@code /api/v1/participations} 경로로 제공한다.
 * 응답은 monolithic-app 동일 endpoint 와 byte-equal shape 의 {@link MyParticipationResponse} 이다.</p>
 *
 * @since 2026-05-11
 */
@RestController
@RequestMapping("/api/v1/participations")
@RequiredArgsConstructor
public class MyParticipationController {

    private final ParticipationService participationService;

    /**
     * 내 참여 이력 목록을 페이지 조회한다 — 인증 필수.
     *
     * <p>응답 각 항목은 raid summary nested object + earnedPoints + description 을 포함한다
     * (monolithic-app {@code MyParticipationResponse} 와 동일 shape).</p>
     *
     * @param principal           인증된 사용자 principal
     * @param participationStatus 참여 상태 필터 (선택, null 이면 전체)
     * @param pageable            페이지 설정 (기본 size=20)
     * @return 참여 이력 페이지
     * @since 2026-05-11
     */
    @GetMapping("/my")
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
