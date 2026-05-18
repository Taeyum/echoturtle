package kr.echoturtle.robotcollection.api;

import kr.echoturtle.robotcollection.api.dto.HeatmapDetailResponse;
import kr.echoturtle.robotcollection.application.HeatmapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 히트맵 REST API 컨트롤러.
 *
 * <p>read model 기반 조회이므로 {@code permitAll} 로 공개된다.
 * ETag + {@code Cache-Control: max-age=60} 응답 헤더를 포함하여 1분간 클라이언트 캐시를 허용한다.
 * 예외 처리는 common-web {@code GlobalExceptionHandler} 가 자동 적용하여 RFC 9457 ProblemDetail 형식으로 응답한다.</p>
 *
 * <h3>deprecated param 호환 정책</h3>
 * <p>monolithic 의 {@code bbox} query param 은
 * {@code @Deprecated(since="2026-05-06", forRemoval=true)} 이므로
 * 본 컨트롤러에 포함하지 않는다.
 * 클라이언트가 {@code bbox=...} 를 query string 으로 전달하더라도 응답 계산에는 반영하지 않으며
 * 정상(200) 응답을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/heatmaps")
@RequiredArgsConstructor
public class HeatmapController {

    private final HeatmapService heatmapService;

    /**
     * 레이드 ID 기준 히트맵 상세 데이터를 조회한다.
     *
     * <p>ETag (응답 본문 hashCode 기반) 와 {@code Cache-Control: max-age=60} 헤더를 포함한다.
     * 클라이언트가 {@code If-None-Match} 헤더에 일치하는 ETag 를 전달하면 304 Not Modified 를 반환한다.
     * 수거 이벤트가 없는 레이드는 cells 를 빈 리스트로 반환하고 200 으로 응답한다.
     * raidId 에 해당하는 레이드가 없으면 404 ProblemDetail 로 응답한다.</p>
     *
     * <p>monolithic 의 {@code bbox} query param 은 deprecated 이므로 본 endpoint 에서는 수신해도
     * 응답 계산에 반영하지 않는다 — deprecated param 호환 정책.</p>
     *
     * @param raidId      레이드 ID
     * @param bboxIgnored monolithic 호환용 미사용 예약 파라미터. 현재 응답에 반영하지 않으며 제거 예정이다
     * @param ifNoneMatch 조건부 GET 헤더 (클라이언트 보유 ETag). 일치 시 304 반환
     * @return 히트맵 상세 응답 (200 OK) 또는 304 Not Modified
     * @throws kr.echoturtle.common.web.BusinessException raidId 미존재 시 RCL_001 (404)
     * @since 2026-05-18
     */
    @GetMapping("/{raidId}")
    public ResponseEntity<HeatmapDetailResponse> detail(
            @PathVariable final UUID raidId,
            @Deprecated(since = "2026-05-06", forRemoval = true)
            @RequestParam(name = "bbox", required = false) final String bboxIgnored,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = HttpHeaders.IF_NONE_MATCH, required = false) final String ifNoneMatch) {

        final HeatmapDetailResponse response = this.heatmapService.detail(raidId);

        // ETag 는 cells 내용 기반으로 산출한다. generatedAt 은 매 요청마다 달라지므로 제외한다.
        final int cellsHash = response.cells().hashCode();
        final String etag = "\"" + raidId.toString().replace("-", "") + "-" + Integer.toHexString(cellsHash) + "\"";

        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).build();
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS))
                .eTag(etag)
                .body(response);
    }
}
