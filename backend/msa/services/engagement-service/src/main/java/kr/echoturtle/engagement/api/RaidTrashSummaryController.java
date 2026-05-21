package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.api.dto.RaidTrashSummaryResponse;
import kr.echoturtle.engagement.application.RaidTrashSummaryQueryService;
import kr.echoturtle.engagement.domain.RaidTrashSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 레이드 쓰레기 종류 집계 공개 조회 엔드포인트를 제공한다.
 *
 * <p>robot-collection-service 에서 수집된 수거 기록을 raid 별로 집계한 결과를 반환한다.
 * 비인증 사용자도 접근 가능한 공개 API 이다. SecurityConfig 에서 permitAll 로 허용된다.</p>
 *
 * @since 2026-05-13
 */
@RestController
@RequestMapping("/api/v1/raids")
@RequiredArgsConstructor
public class RaidTrashSummaryController {

    private final RaidTrashSummaryQueryService raidTrashSummaryQueryService;

    /**
     * 레이드의 쓰레기 종류별 수거 집계를 조회한다.
     *
     * <p>집계 행이 없는 레이드에 대해서는 빈 items 배열을 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 쓰레기 종류별 집계 응답 (200 OK)
     * @since 2026-05-13
     */
    @GetMapping("/{raidId}/trash-summary")
    public ResponseEntity<RaidTrashSummaryResponse> getTrashSummary(
            @PathVariable final UUID raidId) {
        final List<RaidTrashSummary> summaries =
                this.raidTrashSummaryQueryService.findByRaidId(raidId);
        final List<RaidTrashSummaryResponse.Item> items = summaries.stream()
                .map(s -> new RaidTrashSummaryResponse.Item(s.getTrashType().name(), s.getCount()))
                .toList();
        return ResponseEntity.ok(new RaidTrashSummaryResponse(raidId, items));
    }
}
