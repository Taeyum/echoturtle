package kr.echoturtle.engagement.api;

import jakarta.validation.Valid;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.api.dto.ActiveRaidCountResponse;
import kr.echoturtle.engagement.api.dto.ActiveRaidResponse;
import kr.echoturtle.engagement.api.dto.CitizenRaidLocationStatsResponse;
import kr.echoturtle.engagement.api.dto.CitizenRaidSort;
import kr.echoturtle.engagement.api.dto.CreateRaidRequest;
import kr.echoturtle.engagement.application.dto.HostQrSessionMetaResponse;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.api.dto.RaidParticipantsCountResponse;
import kr.echoturtle.engagement.api.dto.RaidRequest;
import kr.echoturtle.engagement.api.dto.RaidResponse;
import kr.echoturtle.engagement.api.dto.UnifiedRaidResponse;
import kr.echoturtle.engagement.api.dto.UpdateRaidRequest;
import kr.echoturtle.engagement.application.HomeRaidQueryService;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.application.RaidService.CitizenRaidsMeta;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 CRUD, 상태 전이 및 read-only 조회 엔드포인트를 제공한다.
 *
 * <p>시민 레이드 — 인증된 모든 사용자가 생성 가능.
 * 공식 레이드 — ADMIN/SUPER_ADMIN 역할만 생성 가능.
 * 활성 레이드 조회 및 참여자 수 조회 — 인증 불필요 (home-service composite 용 downstream).</p>
 *
 * <p>신규 표준 경로: {@code POST /api/v1/raids}, {@code PATCH /api/v1/raids/{raidId}}, {@code GET /api/v1/raids/me}.
 * 기존 alias ({@code /citizen}, {@code /citizen/{raidId}}, {@code /my}) 는 Deprecated 처리하여
 * 2026-08-15 서비스 종료 예정이다.</p>
 *
 * @since 2026-05-11
 */
@RestController
@RequestMapping("/api/v1/raids")
@RequiredArgsConstructor
public class RaidController {

    private final RaidService raidService;
    private final RaidQueryService raidQueryService;
    private final HomeRaidQueryService homeRaidQueryService;
    private final RaidResponseFactory raidResponseFactory;
    private final RaidActorResolver raidActorResolver;

    /**
     * 지정 유형의 활성 레이드 단건을 조회한다.
     *
     * <p>활성 레이드가 없거나 만료된 경우 204 No Content 를 반환한다.
     * 알 수 없는 {@code type} 값은 Spring MVC 가 {@link org.springframework.web.method.annotation.MethodArgumentTypeMismatchException} 으로
     * 변환하여 {@link kr.echoturtle.engagement.api.error.EngagementExceptionHandler#handleTypeMismatch} 가 400 을 반환한다.</p>
     *
     * @param type 레이드 유형 (예: OFFICIAL, CITIZEN)
     * @return 활성 레이드 응답 (200) 또는 No Content (204)
     * @since 2026-05-16
     */
    @GetMapping("/active")
    public ResponseEntity<ActiveRaidResponse> getActiveRaid(
            @RequestParam final RaidType type) {
        return this.raidQueryService.findActiveRaid(type)
                .map(raid -> ResponseEntity.ok(ActiveRaidResponse.from(raid)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NO_CONTENT).build());
    }

    /**
     * 지정 유형의 만료되지 않은 활성 레이드 수를 조회한다.
     *
     * <p>{@code endAt IS NULL OR endAt > now} 필터를 적용하여 만료 레이드를 제외한 수를 반환한다.
     * 알 수 없는 {@code type} 값은 Spring MVC 가 {@link org.springframework.web.method.annotation.MethodArgumentTypeMismatchException} 으로
     * 변환하여 {@link kr.echoturtle.engagement.api.error.EngagementExceptionHandler#handleTypeMismatch} 가 400 을 반환한다.</p>
     *
     * @param type 레이드 유형 (예: OFFICIAL, CITIZEN)
     * @return 활성 레이드 수 응답 (200)
     * @since 2026-05-16
     */
    @GetMapping("/active-count")
    public ResponseEntity<ActiveRaidCountResponse> getActiveCount(
            @RequestParam final RaidType type) {
        final int count = this.raidQueryService.countActive(type);
        return ResponseEntity.ok(new ActiveRaidCountResponse(type, count));
    }

    /**
     * 레이드의 활성 참여자 수를 조회한다.
     *
     * <p>레이드가 존재하지 않아도 {@code count=0} 으로 200 을 반환한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 참여자 수 응답 (200)
     * @since 2026-05-16
     */
    @GetMapping("/{raidId}/participants-count")
    public ResponseEntity<RaidParticipantsCountResponse> getParticipantsCount(
            @PathVariable final UUID raidId) {
        final long count = this.raidQueryService.countParticipants(raidId);
        return ResponseEntity.ok(new RaidParticipantsCountResponse(raidId, count));
    }

    /**
     * 레이드 단건을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 상세 응답
     * @throws BusinessException 레이드 미존재 시 (ENG_001)
     * @since 2026-05-11
     */
    @GetMapping("/{raidId}")
    public ResponseEntity<RaidResponse.Detail> getRaid(@PathVariable final UUID raidId) {
        final Raid raid = this.raidService.findById(raidId);
        final int currentParticipants = (int) this.raidQueryService.countParticipants(raidId);
        return ResponseEntity.ok(RaidResponse.Detail.from(raid, currentParticipants));
    }

    /**
     * 공식 레이드 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정
     * @return 공식 레이드 목록 페이지
     * @since 2026-05-11
     */
    @GetMapping("/official")
    public ResponseEntity<Page<RaidResponse.Summary>> listOfficialRaids(
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<RaidResponse.Summary> page =
                this.raidService.findByType(RaidType.OFFICIAL, pageable)
                        .map(RaidResponse.Summary::from);
        return ResponseEntity.ok(page);
    }

    /**
     * 시민 레이드 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정
     * @return 시민 레이드 목록 페이지
     * @since 2026-05-11
     */
    @GetMapping("/citizen")
    public ResponseEntity<Page<RaidResponse.Summary>> listCitizenRaids(
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<RaidResponse.Summary> page =
                this.raidService.findByType(RaidType.CITIZEN, pageable)
                        .map(RaidResponse.Summary::from);
        return ResponseEntity.ok(page);
    }

    /**
     * 시민 레이드 위치 통계를 조회한다.
     *
     * <p>가시 레이드 전체 목록과 참여자 수 기준 Hot 레이드를 반환한다.
     * 생성자 닉네임은 user-service 배치 조회로 조합하며, user-service 응답 불능 시 null 로 반환한다.</p>
     *
     * @return 시민 레이드 위치 통계 응답
     */
    @GetMapping("/citizen/location-stats")
    public ResponseEntity<CitizenRaidLocationStatsResponse> getCitizenLocationStats() {
        final CitizenRaidsMeta meta = this.raidService.findCitizenRaidsMeta();
        final List<UnifiedRaidResponse> responses = this.raidResponseFactory
                .toUnifiedResponseList(meta.raids(), meta.now());
        final List<UnifiedRaidResponse> hotRaids = responses.stream()
                .sorted(Comparator.comparing(UnifiedRaidResponse::currentParticipants).reversed()
                        .thenComparing(UnifiedRaidResponse::scheduledAt))
                .limit(2)
                .toList();
        final int activeCount = (int) responses.stream()
                .filter(r -> r.status() == RaidStatus.ACTIVE)
                .count();
        final int scheduledCount = (int) responses.stream()
                .filter(r -> r.status() == RaidStatus.SCHEDULED)
                .count();
        return ResponseEntity.ok(new CitizenRaidLocationStatsResponse(
                responses.size(), activeCount, scheduledCount, responses, hotRaids));
    }

    /**
     * 정렬 조건으로 시민 레이드를 탐색한다.
     *
     * <p>생성자 닉네임은 user-service 배치 조회로 조합하며, user-service 응답 불능 시 null 로 반환한다.</p>
     *
     * @param sort     정렬 기준 (LATEST | PARTICIPANTS | DISTANCE)
     * @param lat      기준 위도 (DISTANCE 정렬 시)
     * @param lng      기준 경도 (DISTANCE 정렬 시)
     * @param pageable 페이지 설정
     * @return 시민 레이드 탐색 페이지
     */
    @GetMapping("/citizen/explore")
    public ResponseEntity<Page<UnifiedRaidResponse>> exploreCitizenRaids(
            @RequestParam(defaultValue = "LATEST") final CitizenRaidSort sort,
            @RequestParam(required = false) final Double lat,
            @RequestParam(required = false) final Double lng,
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<Raid> raidPage = this.raidService.exploreCitizenRaidsSorted(sort, lat, lng, pageable);
        final OffsetDateTime now = OffsetDateTime.now();
        final List<UnifiedRaidResponse> content = this.raidResponseFactory
                .toUnifiedResponseList(raidPage.getContent(), now);
        return ResponseEntity.ok(new PageImpl<>(content, pageable, raidPage.getTotalElements()));
    }

    /**
     * 내가 생성한 시민 레이드 목록을 조회한다 — 표준 경로.
     *
     * @param principal 인증된 사용자 principal
     * @param pageable  페이지 설정
     * @return 내 시민 레이드 목록 페이지 (200 OK)
     * @since 2026-05-17
     */
    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Page<RaidResponse.Summary>> listMyRaidsV2(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<RaidResponse.Summary> page =
                this.raidService.findMyRaids(principal.userId(), pageable)
                        .map(RaidResponse.Summary::from);
        return ResponseEntity.ok(page);
    }

    /**
     * 내가 생성한 시민 레이드 목록을 조회한다 — Deprecated alias.
     *
     * <p>{@code GET /api/v1/raids/me} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param pageable  페이지 설정
     * @return 내 시민 레이드 목록 페이지
     * @since 2026-05-11
     * @deprecated {@code GET /api/v1/raids/me} 를 사용하세요.
     */
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<Page<RaidResponse.Summary>> listMyRaids(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PageableDefault(size = 20) final Pageable pageable) {
        final Page<RaidResponse.Summary> page =
                this.raidService.findMyRaids(principal.userId(), pageable)
                        .map(RaidResponse.Summary::from);
        return ResponseEntity.ok(page);
    }

    /**
     * 시민 레이드를 생성한다 — 표준 경로.
     *
     * <p>인증된 USER/ADMIN/SUPER_ADMIN 역할의 사용자가 시민 레이드를 생성한다.
     * {@code scheduledAt < endAt} 위반 시 422 를 반환한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param request   생성 요청 DTO (Bean Validation 적용)
     * @return 생성된 레이드의 {@link UnifiedRaidResponse} (201 Created + Location 헤더)
     * @throws BusinessException 시간 순서 위반 시 (ENG_002)
     * @since 2026-05-17
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<UnifiedRaidResponse> createRaid(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final CreateRaidRequest request) {
        if (!request.isScheduleWindowValid()) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE);
        }
        final Raid raid = this.raidService.createCitizenRaid(
                principal.userId(),
                request.title(),
                request.description(),
                request.locationName(),
                request.locationLat(),
                request.locationLng(),
                request.capacity(),
                request.scheduledAt(),
                request.endAt(),
                ActorState.fromAccountState(principal.accountState())
        );
        final UnifiedRaidResponse response = this.raidResponseFactory.toUnifiedResponse(
                raid, 1, OffsetDateTime.now());
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + raid.getId()))
                .body(response);
    }

    /**
     * 시민 레이드를 생성한다 — Deprecated alias.
     *
     * <p>{@code POST /api/v1/raids} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param request   생성 요청 DTO
     * @return 생성된 레이드 응답 (201 Created)
     * @since 2026-05-11
     * @deprecated {@code POST /api/v1/raids} 를 사용하세요.
     */
    @PostMapping("/citizen")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<RaidResponse.Detail> createCitizenRaid(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final RaidRequest.Create request) {
        final Raid raid = this.raidService.createCitizenRaid(
                principal.userId(),
                request.title(),
                request.description(),
                request.locationName(),
                request.locationLat(),
                request.locationLng(),
                request.capacity(),
                request.scheduledAt(),
                request.endAt(),
                ActorState.fromAccountState(principal.accountState())
        );
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + raid.getId()))
                .body(RaidResponse.Detail.from(raid, 1));
    }

    /**
     * 공식 레이드를 생성한다 — ADMIN/SUPER_ADMIN 역할만 가능하다.
     *
     * @param principal 인증된 관리자 principal
     * @param request   생성 요청 DTO
     * @return 생성된 레이드 응답 (201 Created)
     * @since 2026-05-11
     */
    @PostMapping("/official")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<RaidResponse.Detail> createOfficialRaid(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final RaidRequest.Create request) {
        final Raid raid = this.raidService.createOfficialRaid(
                principal.userId(),
                request.title(),
                request.description(),
                request.locationName(),
                request.locationLat(),
                request.locationLng(),
                request.capacity(),
                request.scheduledAt(),
                request.endAt()
        );
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + raid.getId()))
                .body(RaidResponse.Detail.from(raid));
    }

    /**
     * 레이드 정보를 수정한다 — 표준 경로.
     *
     * <p>레이드 소유자이거나 ADMIN/SUPER_ADMIN 역할이면 수정 가능하다.
     * SpEL 권한 표현식 {@code @raidActorResolver.canUpdate} 가 역할을 사전 확인한 후,
     * service 계층에서 소유자 검증을 추가로 수행한다.</p>
     *
     * @param raidId         레이드 ID
     * @param authentication 현재 Authentication 객체 (SpEL 컨텍스트용)
     * @param principal      인증된 사용자 principal
     * @param request        수정 요청 DTO (Partial Update, null 필드 무시)
     * @return 수정된 레이드 응답 {@link UnifiedRaidResponse} (200 OK)
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003), 시간 순서 위반 (ENG_002)
     * @since 2026-05-17
     */
    @PatchMapping("/{raidId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<UnifiedRaidResponse> updateRaid(
            @PathVariable final UUID raidId,
            final Authentication authentication,
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final UpdateRaidRequest request) {
        if (!request.isScheduleWindowValid()) {
            throw new BusinessException(EngagementErrorCode.INVALID_RAID_STATE);
        }
        final Raid raid = this.raidService.updateCitizenRaid(
                raidId,
                principal.userId(),
                request.title(),
                request.description(),
                request.locationName(),
                request.locationLat(),
                request.locationLng(),
                request.capacity(),
                request.scheduledAt(),
                request.endAt()
        );
        final UnifiedRaidResponse response = this.raidResponseFactory.toUnifiedResponse(
                raid,
                (int) this.raidService.countActiveParticipants(raidId),
                OffsetDateTime.now());
        return ResponseEntity.ok(response);
    }

    /**
     * 시민 레이드 정보를 수정한다 — Deprecated alias.
     *
     * <p>{@code PATCH /api/v1/raids/{raidId}} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @param request   수정 요청 DTO
     * @return 수정된 레이드 응답
     * @throws BusinessException 레이드 미존재 (ENG_001) 또는 권한 없음 (ENG_003)
     * @since 2026-05-11
     * @deprecated {@code PATCH /api/v1/raids/{raidId}} 를 사용하세요.
     */
    @PatchMapping("/citizen/{raidId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<RaidResponse.Detail> updateCitizenRaid(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestBody final RaidRequest.Update request) {
        final Raid raid = this.raidService.updateCitizenRaid(
                raidId,
                principal.userId(),
                request.title(),
                request.description(),
                request.locationName(),
                request.locationLat(),
                request.locationLng(),
                request.capacity(),
                request.scheduledAt(),
                request.endAt()
        );
        return ResponseEntity.ok(RaidResponse.Detail.from(raid));
    }

    /**
     * 레이드를 활성화하고 호스트 QR 세션 토큰을 발급한다 — SCHEDULED → ACTIVE 상태 전이 (표준 경로).
     *
     * <p>raw QR 토큰은 이 응답에서만 1회 노출된다. 클라이언트는 즉시 QR 코드로 렌더링해야 한다.
     * 이미 활성 QR 세션이 존재하면 409 Conflict 를 반환한다.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 호스트 QR 세션 응답 (201 Created)
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           활성화 시점 아님 (ENG_013), 상태 전이 불가 (ENG_017),
     *                           활성 QR 세션 충돌 (ENG_020)
     * @since 2026-05-17
     */
    @PostMapping("/{raidId}/activation")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<HostQrSessionResponse> activateRaid(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final HostQrSessionResponse response = this.raidService.activate(raidId, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * 레이드를 활성화한다 — SCHEDULED → ACTIVE 상태 전이 (Deprecated alias).
     *
     * <p>{@code POST /api/v1/raids/{raidId}/activation} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 활성화된 레이드 응답
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003), 상태 전이 불가 (ENG_002)
     * @since 2026-05-11
     * @deprecated {@code POST /api/v1/raids/{raidId}/activation} 을 사용하세요.
     */
    @PostMapping("/{raidId}/start")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<RaidResponse.Detail> startRaid(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final Raid raid = this.raidService.activateRaid(raidId, principal.userId());
        return ResponseEntity.ok(RaidResponse.Detail.from(raid));
    }

    /**
     * 레이드를 완료 처리한다 — ACTIVE → COMPLETED 상태 전이 (표준 경로).
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003), 완료 불가 상태 (ENG_019)
     * @since 2026-05-17
     */
    @PostMapping("/{raidId}/completion")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> completeRaidV2(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.raidService.complete(raidId, principal.userId());
        return ResponseEntity.noContent().build();
    }

    /**
     * 레이드를 완료 처리한다 — ACTIVE → COMPLETED 상태 전이 (Deprecated alias).
     *
     * <p>{@code POST /api/v1/raids/{raidId}/completion} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003), 상태 전이 불가 (ENG_002)
     * @since 2026-05-11
     * @deprecated {@code POST /api/v1/raids/{raidId}/completion} 을 사용하세요.
     */
    @PostMapping("/{raidId}/complete")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<Void> completeRaid(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.raidService.completeRaid(raidId, principal.userId());
        return ResponseEntity.noContent().build();
    }

    /**
     * 레이드 취소를 요청한다 — SCHEDULED|ACTIVE → CANCELLED 상태 전이 (표준 경로).
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                           취소 마감 경과 (ENG_014), 취소 불가 상태 (ENG_018)
     * @since 2026-05-17
     */
    @PostMapping("/{raidId}/cancellation-requests")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Void> requestCancellation(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.raidService.requestCancellation(raidId, principal.userId());
        return ResponseEntity.noContent().build();
    }

    /**
     * 레이드를 취소한다 — Deprecated alias.
     *
     * <p>{@code POST /api/v1/raids/{raidId}/cancellation-requests} 신규 경로로 이전하세요. 2026-08-15 서비스 종료 예정.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재 (ENG_001), 권한 없음 (ENG_003)
     * @since 2026-05-11
     * @deprecated {@code POST /api/v1/raids/{raidId}/cancellation-requests} 를 사용하세요.
     */
    @DeleteMapping("/{raidId}")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    @Deprecated(forRemoval = true)
    public ResponseEntity<Void> cancelRaid(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.raidService.cancelRaid(raidId, principal.userId());
        return ResponseEntity.noContent().build();
    }

    /**
     * 만료되지 않은 활성 레이드 목록을 페이지 조회한다 — 비회원 공개.
     *
     * <p>home 화면 active 탭 전용 endpoint 이다.
     * {@code endAt IS NULL OR endAt > now} 필터로 만료 레이드를 DB 레벨에서 제거하며,
     * 모든 유형(CITIZEN + OFFICIAL)의 레이드를 {@code startAt} 내림차순으로 반환한다.</p>
     *
     * <p>{@code page} 파라미터가 음수이면 400 을 반환한다.</p>
     *
     * @param page     페이지 번호 (0 이상, 기본값 0)
     * @param size     페이지 크기 (기본값 5)
     * @return 만료되지 않은 활성 레이드 통합 응답 페이지 (200 OK)
     * @throws ResponseStatusException page 음수 시 400 BAD_REQUEST
     * @since 2026-05-17
     */
    @GetMapping("/home/active")
    public ResponseEntity<Page<UnifiedRaidResponse>> listActiveHomeRaids(
            @RequestParam(defaultValue = "0") final int page,
            @RequestParam(defaultValue = "5") final int size) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page 파라미터는 0 이상이어야 합니다");
        }
        final Pageable pageable = PageRequest.of(page, size <= 0 ? 5 : size,
                Sort.by(Sort.Direction.DESC, "startAt"));
        final OffsetDateTime now = OffsetDateTime.now();
        final Page<Raid> raidPage = this.homeRaidQueryService.findActive(pageable);
        final List<UnifiedRaidResponse> content = this.raidResponseFactory
                .toUnifiedResponseList(raidPage.getContent(), now);
        return ResponseEntity.ok(new PageImpl<>(content, pageable, raidPage.getTotalElements()));
    }

    /**
     * 예정 레이드 상위 5건을 조회한다 — 비회원 공개.
     *
     * <p>home 화면 idle 탭 전용 endpoint 이다.
     * SCHEDULED 상태의 레이드를 {@code scheduledAt} 오름차순으로 정렬하여 최대 5건을 반환한다.
     * 페이지가 아닌 고정 List 로 반환한다.</p>
     *
     * @return 예정 레이드 통합 응답 목록 (최대 5건, 200 OK)
     * @since 2026-05-17
     */
    @GetMapping("/home/idle")
    public ResponseEntity<List<UnifiedRaidResponse>> listIdleHomeRaids() {
        final OffsetDateTime now = OffsetDateTime.now();
        final List<Raid> raids = this.homeRaidQueryService.findIdle();
        return ResponseEntity.ok(this.raidResponseFactory.toUnifiedResponseList(raids, now));
    }

    /**
     * 활성 호스트 QR 세션 메타 정보를 조회한다 — raw 토큰 미포함.
     *
     * <p>레이드 소유자만 조회 가능하다.
     * 활성 QR 세션이 없거나 만료된 경우 404 를 반환한다.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 호스트 QR 세션 메타 응답 (URL + 만료 시각, 200 OK)
     * @throws kr.echoturtle.common.web.BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                                                    활성 QR 세션 없음 (ENG_016)
     * @since 2026-05-17
     */
    @GetMapping("/{raidId}/host-qr")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<HostQrSessionMetaResponse> getHostQrMeta(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(this.raidService.getHostQrMeta(raidId, principal.userId()));
    }

    /**
     * 호스트 QR 토큰을 재발급한다 — raw 토큰 1회 노출.
     *
     * <p>레이드 소유자만 재발급 가능하다. 재발급 시 이전 QR hash 가 즉시 무효화된다.
     * raw 토큰은 이 응답에서만 1회 노출되며, 이후 재조회가 불가하다.</p>
     *
     * @param raidId    레이드 ID
     * @param principal 인증된 사용자 principal
     * @return 호스트 QR 세션 응답 (새 raw 토큰 포함, 201 Created)
     * @throws kr.echoturtle.common.web.BusinessException 미존재 (ENG_001), 권한 없음 (ENG_003),
     *                                                    ACTIVE 아닌 상태 재발급 시도 (ENG_020)
     * @since 2026-05-17
     */
    @PostMapping("/{raidId}/host-qr/reissue")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<HostQrSessionResponse> reissueHostQr(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final HostQrSessionResponse response = this.raidService.reissueHostQr(raidId, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
