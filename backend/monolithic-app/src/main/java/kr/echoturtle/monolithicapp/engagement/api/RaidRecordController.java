package kr.echoturtle.monolithicapp.engagement.api;

import jakarta.servlet.http.HttpServletRequest;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.RaidRecordQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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

    private static final String RECORD_PHOTO_NOT_IMPLEMENTED_CODE = "RECORD_PHOTO_NOT_IMPLEMENTED";
    private static final String RECORD_PHOTO_NOT_IMPLEMENTED_MESSAGE =
        "종류별 사진 endpoint 는 다음 단계에서 구현 예정입니다";

    private final RaidLifecycleService raidLifecycleService;
    private final RaidRecordQueryService raidRecordQueryService;
    private final ProblemDetailFactory problemDetailFactory;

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

    /**
     * 완료된 공식 레이드의 상세 read 응답을 조회한다.
     *
     * <p>raid 기본 정보, 참여자·수거 통계, 종류별 수거 수량, 공식 heatmap, 종류별 사진 endpoint hint 를 단일 contract 로 반환한다.
     * Phase 1 에서는 종류별 사진 metadata 가 아직 없으므로 collectionByType 의 photoCount=0, photosEndpoint=null 로 반환한다.
     *
     * @param raidId 레이드 ID
     * @return 공식 레이드 상세 read 응답
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-08
     */
    @GetMapping("/official/{raidId}")
    public OfficialRecordDetailResponse officialRecordDetail(@PathVariable final UUID raidId) {
        return this.raidRecordQueryService.findOfficialDetail(raidId);
    }

    /**
     * 종류별 사진 endpoint 의 Phase 1 stub — raid 유효성 선행 검증 후 501 Not Implemented {@link ProblemDetail} 을 반환한다.
     *
     * <p>raid 가 존재하지 않거나 official·COMPLETED 가 아닌 경우 {@code RAID_NOT_FOUND(ENG_001)} 을 우선 반환하여
     * frontend 가 contract 위반 호출과 단순 미구현 차이를 빠르게 인지하도록 한다.
     *
     * @param raidId 레이드 ID
     * @param request 현재 HTTP 요청 (instance URI 추적용)
     * @return 501 Not Implemented {@link ProblemDetail} 본문 (raid 유효성 통과 시)
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-08
     */
    @GetMapping("/official/{raidId}/trash-photos")
    public ResponseEntity<ProblemDetail> officialRecordTrashPhotos(
        @PathVariable final UUID raidId,
        final HttpServletRequest request
    ) {
        this.raidRecordQueryService.validateOfficialCompleted(raidId);
        final ProblemDetail problem = this.problemDetailFactory.of(
            HttpStatus.NOT_IMPLEMENTED,
            RECORD_PHOTO_NOT_IMPLEMENTED_CODE,
            RECORD_PHOTO_NOT_IMPLEMENTED_MESSAGE,
            request
        );
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(problem);
    }
}
