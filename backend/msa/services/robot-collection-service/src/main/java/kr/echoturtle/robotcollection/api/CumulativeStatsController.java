package kr.echoturtle.robotcollection.api;

import kr.echoturtle.robotcollection.api.dto.CumulativeOfficialCountResponse;
import kr.echoturtle.robotcollection.application.CumulativeStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 누적 수거 통계 REST API 컨트롤러.
 *
 * <p>OFFICIAL 레이드에 연결된 누적 쓰레기 수거 건수를 제공한다.
 * home-service composite({@code /api/v1/home/active}) 의 {@code cumulativeStats.officialCollectedCount}
 * 필드를 채우기 위한 cross-service 호출 endpoint 로 {@code permitAll} 로 공개된다.</p>
 *
 * <p>예외 처리는 common-web GlobalExceptionHandler 가 자동 적용하여 RFC 9457 ProblemDetail 형식으로 응답한다.
 * 5xx 오류는 silent zero 처리 없이 그대로 전파한다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/collections")
@RequiredArgsConstructor
public class CumulativeStatsController {

    private final CumulativeStatsService cumulativeStatsService;

    /**
     * OFFICIAL 레이드에 연결된 LOST 제외 누적 쓰레기 수거 건수를 조회한다.
     *
     * <p>데이터가 없어도 항상 200 으로 응답하며 {@code officialCollectedCount=0} 을 반환한다.
     * DB 또는 서비스 오류 시 5xx ProblemDetail 을 그대로 전파한다 (silent zero 금지).</p>
     *
     * @return 누적 공식 수거 건수 응답 (200 OK)
     * @since 2026-05-17
     */
    @GetMapping("/cumulative/official-count")
    public ResponseEntity<CumulativeOfficialCountResponse> officialCount() {
        final long count = this.cumulativeStatsService.countOfficialCollected();
        return ResponseEntity.ok(new CumulativeOfficialCountResponse(count));
    }
}
