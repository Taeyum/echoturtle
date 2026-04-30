package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 완료된 레이드 기록 조회 컨트롤러 — {@code /api/v1/raid-records} 하위 엔드포인트.
 *
 * <p>status=COMPLETED 레이드만 반환한다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/raid-records")
@RequiredArgsConstructor
public class RaidRecordController {

    private final RaidLifecycleService raidLifecycleService;

    /**
     * 완료된 공식 레이드 기록 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정
     * @return COMPLETED 공식 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/official")
    public PageResponse<RaidResponse> officialRecords(final Pageable pageable) {
        return this.raidLifecycleService.findCompletedByType(RaidType.OFFICIAL, pageable);
    }

    /**
     * 완료된 시민 레이드 기록 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정
     * @return COMPLETED 시민 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/citizen")
    public PageResponse<RaidResponse> citizenRecords(final Pageable pageable) {
        return this.raidLifecycleService.findCompletedByType(RaidType.CITIZEN, pageable);
    }

    /**
     * 완료된 시민 레이드 기록 단건을 조회한다 — COMPLETED 상태만 반환한다.
     *
     * <p>SCHEDULED/ACTIVE 레이드는 {@code RAID_NOT_FOUND(ENG_001)}을 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return COMPLETED 상태 레이드 응답 DTO
     * @throws BusinessException 레이드 미존재 또는 COMPLETED 아닌 경우 (ENG_001)
     * @since 2026-04-23
     */
    @GetMapping("/citizen/{raidId}")
    public CitizenRecordDetailResponse citizenRecordDetail(@PathVariable final UUID raidId) {
        return this.raidLifecycleService.findCompletedById(raidId, RaidType.CITIZEN);
    }
}
