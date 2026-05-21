package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.dto.MyParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 참여 이력 조회 컨트롤러.
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/users/me/participations")
@RequiredArgsConstructor
public class UserParticipationController {

    private final ParticipationService participationService;

    /**
     * 현재 로그인한 사용자의 참여 이력을 페이지 조회한다.
     *
     * @param principal           JWT에서 추출된 사용자 principal
     * @param participationStatus 참여 상태 필터 — {@link ParticipationStatus} enum 값 (선택, null이면 전체)
     * @param pageable            페이지 설정
     * @return 내 참여 이력 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping
    public PageResponse<MyParticipationResponse> list(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(value = "participationStatus", required = false) final ParticipationStatus participationStatus,
            final Pageable pageable) {
        return this.participationService.findMyParticipations(principal.userId(), participationStatus, pageable);
    }
}
