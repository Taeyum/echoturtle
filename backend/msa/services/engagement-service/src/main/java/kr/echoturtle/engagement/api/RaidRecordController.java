package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.RaidRecordResponse;
import kr.echoturtle.engagement.api.dto.UnifiedRaidResponse;
import kr.echoturtle.engagement.application.OfficialRecordQueryService;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.record.application.TrashPhotoQueryService;
import kr.echoturtle.engagement.record.application.dto.RecordTrashPhotoCursorResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 완료된 레이드 기록 공개 조회 엔드포인트를 제공한다.
 *
 * <p>비인증 사용자도 대부분 접근 가능한 공개 API 다. SecurityConfig 에서 permitAll 로 허용된다.
 * 단, {@code /official/{raidId}/trash-photos} 는 인증 정보가 없는 완전 익명 요청에 대해
 * 401 을 반환한다 — {@link UserPrincipal} 또는 {@link GuestPrincipal} 이 없으면 응답 거부.</p>
 *
 * @since 2026-05-11
 */
@Validated
@RestController
@RequestMapping("/api/v1/raid-records")
@RequiredArgsConstructor
public class RaidRecordController {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRecordQueryService raidRecordQueryService;
    private final OfficialRecordQueryService officialRecordQueryService;
    private final TrashPhotoQueryService trashPhotoQueryService;
    private final RaidResponseFactory raidResponseFactory;
    private final RaidQueryService raidQueryService;
    private final EngagementParticipationRepository engagementParticipationRepository;
    private final UserLookupPort userLookupPort;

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
     * 완료된 공식 레이드의 종류별 사진 cursor pagination 응답을 조회한다.
     *
     * <p>trashType 은 필수이며 누락 시 400 ({@code COMMON_003}) 을 반환한다.
     * size 는 1..50 범위를 초과하면 422 를 반환한다.
     * cursor 가 없으면 첫 페이지를, cursor 가 있으면 해당 cursor 미만의 다음 페이지를 반환한다.</p>
     *
     * <p>가시성 정책:
     * <ul>
     *   <li>익명 (principal 없음) → 401</li>
     *   <li>HOST (해당 raid 의 creatorId 일치) → RAID_ONLY 포함 전체 반환</li>
     *   <li>활성 PARTICIPANT (APPLIED/VERIFIED 상태) → RAID_ONLY 포함 전체 반환</li>
     *   <li>OUTSIDER (raid 미참여 USER) → RAID_ONLY 항목 제거</li>
     *   <li>{@link GuestPrincipal} → OUTSIDER 와 동일 (RAID_ONLY 항목 제거)</li>
     * </ul>
     * </p>
     *
     * @param raidId       레이드 ID
     * @param trashType    사진 쓰레기 종류 (필수)
     * @param size         페이지 크기 (기본 20, 1..50)
     * @param cursor       다음 페이지 시작 cursor (없으면 첫 페이지)
     * @param rawPrincipal 인증된 사용자 principal
     * @return 종류별 사진 cursor pagination 응답
     * @throws kr.echoturtle.common.web.BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-14
     */
    @GetMapping("/official/{raidId}/trash-photos")
    public ResponseEntity<RecordTrashPhotoCursorResponse> getOfficialTrashPhotos(
            @PathVariable final UUID raidId,
            @RequestParam final TrashReportType trashType,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) final int size,
            @RequestParam(required = false) @Nullable final String cursor,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal) && !(rawPrincipal instanceof GuestPrincipal)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        final UUID requesterId;
        final String requesterRole;

        if (rawPrincipal instanceof UserPrincipal principal) {
            requesterId = principal.userId();
            requesterRole = principal.role();
        } else if (rawPrincipal instanceof GuestPrincipal) {
            requesterId = null;
            requesterRole = null;
        } else {
            requesterId = null;
            requesterRole = null;
        }

        final RecordTrashPhotoCursorResponse response = this.trashPhotoQueryService.findTrashPhotos(
                raidId, trashType, cursor, size, requesterId, requesterRole);
        return ResponseEntity.ok(response);
    }

    /**
     * 완료된 시민 레이드 목록을 페이지 단위로 조회한다.
     *
     * <p>기본 정렬은 {@code scheduledAt DESC}, 기본 페이지 크기는 5 이다.
     * 비인증 요청도 허용된다 — SecurityConfig 에서 {@code permitAll} 로 설정한다.</p>
     *
     * @param pageable 페이지 설정
     * @return 완료된 시민 레이드 통합 응답 페이지
     * @since 2026-05-17
     */
    @GetMapping("/citizen")
    public ResponseEntity<Page<UnifiedRaidResponse>> listCitizenCompleted(
            @PageableDefault(size = 5, sort = "scheduledAt", direction = Sort.Direction.DESC)
            final Pageable pageable) {
        final Page<Raid> raidPage = this.raidRecordQueryService
                .findCompletedByType(RaidType.CITIZEN, pageable);
        final OffsetDateTime now = OffsetDateTime.now();
        final List<UnifiedRaidResponse> content = this.raidResponseFactory
                .toUnifiedResponseList(raidPage.getContent(), now);
        return ResponseEntity.ok(
                new PageImpl<>(content, pageable, raidPage.getTotalElements()));
    }

    /**
     * 완료된 공식 레이드 목록을 페이지 단위로 조회한다.
     *
     * <p>기본 정렬은 {@code scheduledAt DESC}, 기본 페이지 크기는 5 이다.
     * 비인증 요청도 허용된다 — SecurityConfig 에서 {@code permitAll} 로 설정한다.</p>
     *
     * @param pageable 페이지 설정
     * @return 완료된 공식 레이드 통합 응답 페이지
     * @since 2026-05-17
     */
    @GetMapping("/official")
    public ResponseEntity<Page<UnifiedRaidResponse>> listOfficialCompleted(
            @PageableDefault(size = 5, sort = "scheduledAt", direction = Sort.Direction.DESC)
            final Pageable pageable) {
        final Page<Raid> raidPage = this.raidRecordQueryService
                .findCompletedByType(RaidType.OFFICIAL, pageable);
        final OffsetDateTime now = OffsetDateTime.now();
        final List<UnifiedRaidResponse> content = this.raidResponseFactory
                .toUnifiedResponseList(raidPage.getContent(), now);
        return ResponseEntity.ok(
                new PageImpl<>(content, pageable, raidPage.getTotalElements()));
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
        final List<EngagementParticipation> participationList =
                this.engagementParticipationRepository.findByRaidIdAndStatusIn(raidId, ACTIVE_PARTICIPATION_STATUSES);
        final Map<UUID, UserSummaryView> userMap = this.lookupParticipants(participationList);
        final List<RaidRecordResponse.Participant> participants = participationList.stream()
                .map(p -> toParticipantDto(p, userMap.get(p.getUserId())))
                .toList();
        return ResponseEntity.ok(RaidRecordResponse.from(raid, participationList.size(), participants));
    }

    private Map<UUID, UserSummaryView> lookupParticipants(final List<EngagementParticipation> participationList) {
        if (participationList.isEmpty()) {
            return Map.of();
        }
        final List<UUID> userIds = participationList.stream()
                .map(EngagementParticipation::getUserId)
                .distinct()
                .toList();
        final UserLookupResult result = this.userLookupPort.findAllByIds(userIds);
        return switch (result) {
            case UserLookupResult.Ok ok -> ok.summaries();
            case UserLookupResult.UpstreamDown ignored -> Map.of();
        };
    }

    private static RaidRecordResponse.Participant toParticipantDto(
            final EngagementParticipation p, final UserSummaryView summary) {
        final RaidRecordResponse.UserSummary user = summary != null
                ? new RaidRecordResponse.UserSummary(
                        summary.id(), summary.accountState(), summary.role(), summary.nickname())
                : new RaidRecordResponse.UserSummary(p.getUserId(), null, null, null);
        return new RaidRecordResponse.Participant(
                p.getId(),
                p.getRaidId(),
                p.getUserId(),
                user,
                p.getActorStateAtCreation(),
                p.getStatus(),
                p.getVerifiedAt()
        );
    }
}
