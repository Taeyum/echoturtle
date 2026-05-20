package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.api.dto.CumulativeOfficialParticipantCountResponse;
import kr.echoturtle.engagement.application.CumulativeOfficialParticipantsCountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 참여 누적 통계 조회 엔드포인트를 제공한다.
 *
 * <p>home-service 의 composite 응답 조합을 위한 downstream read API 를 제공하며,
 * 인증 없이 호출 가능한 공개 endpoint 이다.</p>
 *
 * @since 2026-05-19
 */
@RestController
@RequestMapping("/api/v1/participations")
@RequiredArgsConstructor
public class CumulativeParticipationController {

    private final CumulativeOfficialParticipantsCountService cumulativeOfficialParticipantsCountService;

    /**
     * 공식 레이드 누적 참여자 수를 조회한다.
     *
     * <p>OFFICIAL 레이드에 APPLIED/VERIFIED/COMPLETED 상태로 참여한 누적 건수를 반환한다.
     * home-service 의 {@code cumulativeStats.officialParticipantCount} 필드를 채우기 위해 사용된다.</p>
     *
     * @return 공식 레이드 누적 참여자 수 응답 (항상 200 반환)
     * @since 2026-05-19
     */
    @GetMapping("/cumulative/official-count")
    public ResponseEntity<CumulativeOfficialParticipantCountResponse> getCumulativeOfficialCount() {
        final long count = this.cumulativeOfficialParticipantsCountService.countOfficialParticipants();
        return ResponseEntity.ok(new CumulativeOfficialParticipantCountResponse(count));
    }
}
