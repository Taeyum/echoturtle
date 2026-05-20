package kr.echoturtle.robotcollection.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.robotcollection.api.dto.LiveTrashPhotosInternalResponse;
import kr.echoturtle.robotcollection.api.dto.LiveTrashStatsInternalResponse;
import kr.echoturtle.robotcollection.application.LiveTrashStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 통계 internal API 컨트롤러.
 *
 * <p>engagement-service 의 cross-service 호출 전용 endpoint 다.
 * {@code /internal/**} 경로는 SecurityConfig 의 {@code authenticated()} 규칙을 적용하여
 * 서비스 간 내부 호출에서만 접근할 수 있다.</p>
 *
 * @since 2026-05-18
 */
@Validated
@RestController
@RequestMapping("/internal/raids")
@RequiredArgsConstructor
public class LiveTrashStatsInternalController {

    private final LiveTrashStatsService liveTrashStatsService;

    /**
     * 레이드 실시간 클래스별 쓰레기 검출 건수 통계를 반환한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아니면 404 ProblemDetail 을 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 실시간 통계 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/{raidId}/trash-stats")
    public ResponseEntity<LiveTrashStatsInternalResponse> getLiveTrashStats(
            @PathVariable final UUID raidId) {
        return ResponseEntity.ok(this.liveTrashStatsService.findLiveStats(raidId));
    }

    /**
     * 레이드의 특정 클래스 실시간 쓰레기 검출 이미지 목록을 반환한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 가 아니면 404 ProblemDetail 을 반환한다.
     * image_url 이 null 인 검출 행은 제외한다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId IoT vision 클래스 번호 (필수)
     * @param size    최대 반환 건수 (1~50, 기본값 20)
     * @return 실시간 이미지 목록 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/{raidId}/trash-photos")
    public ResponseEntity<LiveTrashPhotosInternalResponse> getLiveTrashPhotos(
            @PathVariable final UUID raidId,
            @RequestParam final int classId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) final int size) {
        return ResponseEntity.ok(this.liveTrashStatsService.findLivePhotos(raidId, classId, size));
    }
}
