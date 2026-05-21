package kr.echoturtle.monolithicapp.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.RaidRecordQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 완료된 레이드 기록 조회 컨트롤러 — {@code /api/v1/raid-records} 하위 엔드포인트.
 *
 * <p>status=COMPLETED 레이드만 반환한다.</p>
 *
 * @since 2026-04-23
 */
@Validated
@RestController
@RequestMapping("/api/v1/raid-records")
@RequiredArgsConstructor
public class RaidRecordController {

    private final RaidLifecycleService raidLifecycleService;
    private final RaidRecordQueryService raidRecordQueryService;

    /**
     * 완료된 공식 레이드 기록 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정
     * @return COMPLETED 공식 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/official")
    public PageResponse<RaidResponse> officialRecords(
            @PageableDefault(size = 5, sort = "scheduledAt", direction = Sort.Direction.DESC) final Pageable pageable) {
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
    public PageResponse<RaidResponse> citizenRecords(
            @PageableDefault(size = 5, sort = "scheduledAt", direction = Sort.Direction.DESC) final Pageable pageable) {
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
     * <p>raid 기본 정보, 참여자·수거 통계, 종류별 수거 수량, 공식 heatmap,
     * 종류별 사진 photoCount·photosEndpoint 를 단일 contract 로 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 공식 레이드 상세 read 응답
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-04-23
     */
    @GetMapping("/official/{raidId}")
    public OfficialRecordDetailResponse officialRecordDetail(@PathVariable final UUID raidId) {
        return this.raidRecordQueryService.findOfficialDetail(raidId);
    }

    /**
     * 완료된 공식 레이드의 종류별 사진 cursor pagination 응답을 조회한다.
     *
     * <p>trashType 은 필수이며, size 는 1..50 범위를 초과하면 400 을 반환한다.
     * cursor 가 없으면 첫 페이지를, cursor 가 있으면 해당 cursor 미만의 다음 페이지를 반환한다.
     * visibility 는 응답에 포함되며, frontend 가 자물쇠 아이콘 표시에 사용한다.</p>
     *
     * <p>요청자가 raid 비참여자이고 {@code ADMIN}/{@code SUPER_ADMIN} 도 아니면
     * 응답 list 에서 {@code visibility=RAID_ONLY} 항목을 제거한다.
     * 인증 principal 이 {@link UserPrincipal} 인 경우에만 참여자/role 검증이 동작하며,
     * 그 외 principal (anonymous 등) 은 RAID_ONLY 항목 제거 대상이다.</p>
     *
     * @param raidId       레이드 ID
     * @param trashType    사진 쓰레기 종류 (필수)
     * @param size         페이지 크기 (기본 20, 1..50)
     * @param cursor       다음 페이지 시작 cursor (없으면 첫 페이지)
     * @param rawPrincipal 인증된 사용자 principal (없으면 null)
     * @return 종류별 사진 cursor pagination 응답
     * @throws BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 ({@code ENG_001})
     * @since 2026-05-09
     */
    @GetMapping("/official/{raidId}/trash-photos")
    public RecordTrashPhotoCursorResponse officialRecordTrashPhotos(
            @PathVariable final UUID raidId,
            @RequestParam final TrashReportType trashType,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) final int size,
            @RequestParam(required = false) @Nullable final String cursor,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        final UUID requesterId = rawPrincipal instanceof UserPrincipal principal ? principal.userId() : null;
        final String requesterRole = rawPrincipal instanceof UserPrincipal principal ? principal.role() : null;
        return this.raidRecordQueryService.findOfficialTrashPhotos(
                raidId, trashType, cursor, size, requesterId, requesterRole);
    }
}
