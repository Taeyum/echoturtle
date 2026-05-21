package kr.echoturtle.monolithicapp.robotcollection.api;

import kr.echoturtle.monolithicapp.robotcollection.application.HeatmapService;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 히트맵 REST API 컨트롤러.
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/heatmaps")
@RequiredArgsConstructor
public class HeatmapController {

    private final HeatmapService service;

    /**
     * 레이드 ID 기준 히트맵 상세 데이터를 조회한다.
     *
     * @param raidId    레이드 ID
     * @param bbox      미사용 예약 파라미터. 현재 응답 계산에는 반영하지 않으며 제거 예정이다
     * @param date      날짜 필터 (null이면 전체 기간)
     * @param trashType 쓰레기 유형 필터 (null이면 전체 유형)
     * @return 히트맵 상세 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException raidId 미존재 시 RCL_001(404)
     * @since 2026-04-23
     */
    @GetMapping("/{raidId}")
    public HeatmapDetailResponse detail(
            @PathVariable final UUID raidId,
            @Deprecated(since = "2026-05-06", forRemoval = true)
            @RequestParam(required = false) final String bbox,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate date,
            @RequestParam(required = false) final String trashType) {
        return this.service.detail(raidId, date, trashType);
    }
}
