package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.engagement.application.RaidTrashSummaryQueryService;
import kr.echoturtle.monolithicapp.engagement.dto.RaidTrashSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 레이드별 쓰레기 집계 조회 컨트롤러.
 *
 * <p>레이드 참여자 및 비인증 사용자 모두 조회 가능한 공개 엔드포인트다.</p>
 *
 * @since 2026-05-13
 */
@RestController
@RequestMapping("/api/v1/raids/{raidId}/trash-summary")
@RequiredArgsConstructor
public class RaidTrashSummaryController {

    private final RaidTrashSummaryQueryService raidTrashSummaryQueryService;

    /**
     * 레이드의 쓰레기 유형별 집계를 반환한다.
     *
     * @param raidId 조회할 레이드 ID
     * @return 쓰레기 유형별 집계 응답
     * @since 2026-05-13
     */
    @GetMapping
    public ResponseEntity<RaidTrashSummaryResponse> get(@PathVariable final UUID raidId) {
        return ResponseEntity.ok(this.raidTrashSummaryQueryService.getByRaidId(raidId));
    }
}
