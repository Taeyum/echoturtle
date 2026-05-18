package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashPhotosResponse;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashPhotosResponse.DetectionPhotoItem;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashStatsResponse;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashStatsResponse.TrashTypeCount;
import kr.echoturtle.engagement.application.LiveTrashStatsQueryService;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LivePhotosResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LiveStatsResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 통계 및 사진 목록 엔드포인트를 제공한다.
 *
 * <p>인증 없이 호출 가능한 공개 endpoint 다 (monolithic parity: {@code permitAll}).
 * 내부적으로 robot-collection-service 의 internal API 를 호출하여 데이터를 조회한다.
 * Port 레이어 결과를 API 응답 DTO 로 매핑하는 책임은 본 controller 에 있다.</p>
 *
 * @since 2026-05-18
 */
@Validated
@RestController
@RequestMapping("/api/v1/raids")
@RequiredArgsConstructor
public class RaidLiveTrashController {

    private final LiveTrashStatsQueryService liveTrashStatsQueryService;

    /**
     * 레이드 실시간 클래스별 쓰레기 검출 건수 통계를 반환한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면 404 로 응답한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 실시간 쓰레기 통계 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/{raidId}/trash-stats/live")
    public ResponseEntity<RaidLiveTrashStatsResponse> getLiveTrashStats(
            @PathVariable final UUID raidId) {
        final LiveStatsResult.Ok ok = this.liveTrashStatsQueryService.findLiveStats(raidId);
        return ResponseEntity.ok(toStatsResponse(ok));
    }

    /**
     * 레이드의 특정 클래스 실시간 쓰레기 검출 사진 목록을 반환한다.
     *
     * <p>레이드가 존재하지 않거나 OFFICIAL + ACTIVE 조건을 충족하지 않으면 404 로 응답한다.
     * image_url 이 null 인 검출 행은 제외된다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId IoT vision 클래스 번호 (필수)
     * @param size    최대 반환 건수 (1~50, 기본값 20)
     * @return 실시간 사진 목록 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/{raidId}/trash-photos/live")
    public ResponseEntity<RaidLiveTrashPhotosResponse> getLiveTrashPhotos(
            @PathVariable final UUID raidId,
            @RequestParam final int classId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) final int size) {
        final LivePhotosResult.Ok ok = this.liveTrashStatsQueryService.findLiveTrashPhotos(raidId, classId, size);
        return ResponseEntity.ok(toPhotosResponse(ok));
    }

    private RaidLiveTrashStatsResponse toStatsResponse(final LiveStatsResult.Ok ok) {
        final List<TrashTypeCount> collectionByType = ok.collectionByType().stream()
                .map(v -> new TrashTypeCount(v.classId(), v.className(), v.count()))
                .toList();
        return new RaidLiveTrashStatsResponse(
                ok.raidId(),
                ok.totalCount(),
                collectionByType,
                ok.updatedAt()
        );
    }

    private RaidLiveTrashPhotosResponse toPhotosResponse(final LivePhotosResult.Ok ok) {
        final List<DetectionPhotoItem> photos = ok.photos().stream()
                .map(v -> new DetectionPhotoItem(
                        v.detectionId(),
                        v.classId(),
                        v.className(),
                        v.imageUrl(),
                        v.observedAt()))
                .toList();
        return new RaidLiveTrashPhotosResponse(ok.raidId(), ok.classId(), photos);
    }
}
