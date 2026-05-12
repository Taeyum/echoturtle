package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse;
import kr.echoturtle.engagement.api.dto.RaidRecordResponse;
import kr.echoturtle.engagement.application.OfficialRecordQueryService;
import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.domain.Raid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 완료된 레이드 기록 공개 조회 엔드포인트를 제공한다.
 *
 * <p>비인증 사용자도 접근 가능한 공개 API 다. SecurityConfig 에서 permitAll 로 허용된다.</p>
 *
 * <p>Phase B (photo-service 통합) 에서 가시성 필터링(RAID_ONLY)을 활성화한다.
 * 현재는 photo-service 미연동으로 photos 는 항상 빈 배열이므로
 * {@link RaidRecordQueryService#canReadRaidOnly} 호출을 생략하고 단순화한다.</p>
 *
 * @since 2026-05-11
 */
@RestController
@RequestMapping("/api/v1/raid-records")
@RequiredArgsConstructor
public class RaidRecordController {

    private final RaidRecordQueryService raidRecordQueryService;
    private final OfficialRecordQueryService officialRecordQueryService;

    /**
     * 완료된 공식 레이드의 상세 기록을 조회한다.
     *
     * <p>raid 기본 정보, 참여자·수거 통계, 종류별 수거 수량, heatmap 을 단일 contract 로 반환하며
     * monolithic-app 의 동일 경로 응답과 1:1 호환된다. Phase 1 에서는 iot/robotcollection 미연동으로
     * collectionByType 과 heatmap.tiles 는 빈 배열로 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 공식 레이드 상세 기록 응답
     * @throws kr.echoturtle.common.web.BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    @GetMapping("/official/{raidId}")
    public ResponseEntity<OfficialRecordDetailResponse> getOfficialRecord(
            @PathVariable final UUID raidId) {
        return ResponseEntity.ok(this.officialRecordQueryService.findOfficialDetail(raidId));
    }

    /**
     * 완료된 시민 레이드 기록을 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 기록 응답
     * @since 2026-05-11
     */
    @GetMapping("/citizen/{raidId}")
    public ResponseEntity<RaidRecordResponse> getCitizenRecord(
            @PathVariable final UUID raidId) {
        final Raid raid = this.raidRecordQueryService.findCitizenCompleted(raidId);
        return ResponseEntity.ok(RaidRecordResponse.from(raid));
    }
}
