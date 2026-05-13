package kr.echoturtle.monolithicapp.engagement.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.HomeService;
import kr.echoturtle.monolithicapp.engagement.application.RaidLiveTrashStatsService;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CreateRaidRequest;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRaidLocationStatsResponse;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRaidSort;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashPhotosResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidLiveTrashStatsResponse;
import kr.echoturtle.monolithicapp.engagement.dto.UpdateRaidRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 관리 컨트롤러 — 공식/시민 레이드 CRUD 및 홈 화면 레이드 카드 조회 엔드포인트.
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/raids")
@RequiredArgsConstructor
public class RaidController {

    private final RaidLifecycleService raidLifecycleService;
    private final HomeService homeService;
    private final RaidActorResolver raidActorResolver;
    private final RaidLiveTrashStatsService liveTrashStatsService;

    /**
     * 공식 레이드 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정 (default size=20)
     * @return 공식 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/official")
    public PageResponse<RaidResponse> getOfficial(final Pageable pageable) {
        return this.raidLifecycleService.findByType(RaidType.OFFICIAL, pageable);
    }

    /**
     * 시민 레이드 목록을 페이지 조회한다.
     *
     * @param pageable 페이지 설정 (default size=20)
     * @return 시민 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/citizen")
    public PageResponse<RaidResponse> getCitizen(final Pageable pageable) {
        return this.raidLifecycleService.findByType(RaidType.CITIZEN, pageable);
    }

    @GetMapping("/citizen/location-stats")
    public CitizenRaidLocationStatsResponse getCitizenLocationStats() {
        return this.raidLifecycleService.findCitizenLocationStats();
    }

    @GetMapping("/citizen/explore")
    public PageResponse<RaidResponse> exploreCitizen(
            @RequestParam(defaultValue = "LATEST") final CitizenRaidSort sort,
            @RequestParam(required = false) final Double lat,
            @RequestParam(required = false) final Double lng,
            final Pageable pageable) {
        return this.raidLifecycleService.exploreCitizenRaids(sort, lat, lng, pageable);
    }

    /**
     * 내가 만든 시민 레이드 목록을 페이지 조회한다.
     *
     * @param principal JWT에서 추출된 사용자 principal
     * @param pageable  페이지 설정
     * @return 내 시민 레이드 페이지 응답
     * @since 2026-04-23
     */
    @GetMapping("/me")
    public PageResponse<RaidResponse> getMyRaids(
            @AuthenticationPrincipal final UserPrincipal principal,
            final Pageable pageable) {
        return this.raidLifecycleService.findMyRaids(principal.userId(), pageable);
    }

    /**
     * 홈 화면 진행 중인 레이드 목록을 조회한다.
     *
     * @return ACTIVE 상태 레이드 응답 목록
     * @since 2026-04-23
     */
    @GetMapping("/home/active")
    public List<RaidResponse> getHomeActive() {
        return this.homeService.getActive();
    }

    /**
     * 홈 화면 예정된 레이드 목록을 조회한다 (최대 5건).
     *
     * @return SCHEDULED 상태 레이드 응답 목록 (최대 5건)
     * @since 2026-04-23
     */
    @GetMapping("/home/idle")
    public List<RaidResponse> getHomeIdle() {
        return this.homeService.getIdle();
    }

    /**
     * 레이드 단건을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 레이드 응답 DTO
     * @since 2026-04-23
     */
    @GetMapping("/{raidId}")
    public RaidResponse getOne(@PathVariable final UUID raidId) {
        return this.raidLifecycleService.findById(raidId);
    }

    @GetMapping("/{raidId}/trash-stats/live")
    public RaidLiveTrashStatsResponse getLiveTrashStats(@PathVariable final UUID raidId) {
        return this.liveTrashStatsService.findLiveStats(raidId);
    }

    @GetMapping("/{raidId}/trash-photos/live")
    public RaidLiveTrashPhotosResponse getLiveTrashPhotos(
            @PathVariable final UUID raidId,
            @RequestParam final int classId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) final int size) {
        return this.liveTrashStatsService.findLiveTrashPhotos(raidId, classId, size);
    }

    /**
     * 호스트 활성 QR 세션 메타데이터를 조회한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * <p>인증/Guest 차단은 컨트롤러 {@code @PreAuthorize}에서, resource-level 권한은
     * {@link RaidLifecycleService}가 {@code RaidAuthorization} 빈으로 평가한다.</p>
     *
     * @param raidId         대상 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @return host QR 세션 메타데이터
     * @throws BusinessException 레이드 미존재(ENG_001, 404), 권한 없음(ENG_003, 403)
     * @since 2026-04-30
     */
    @GetMapping("/{raidId}/host-qr")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public HostQrSessionMetaResponse getHostQr(
            @PathVariable final UUID raidId,
            final Authentication authentication) {
        return this.raidLifecycleService.getHostQrSession(raidId, this.raidActorResolver.resolve(authentication));
    }

    /**
     * 공식 레이드를 생성한다 — ADMIN/SUPER_ADMIN 역할만 가능하다.
     *
     * @param principal JWT에서 추출된 사용자 principal
     * @param req       레이드 생성 요청 DTO
     * @return 생성된 레이드 응답 DTO (Location 헤더 포함)
     * @since 2026-04-28
     */
    @PostMapping("/official")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<RaidResponse> createOfficial(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final CreateRaidRequest req) {
        final RaidResponse res = this.raidLifecycleService.createOfficialRaid(principal.userId(), req);
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + res.raidId()))
                .body(res);
    }

    /**
     * 시민 레이드를 생성한다 — 인증된 사용자만 가능하다.
     *
     * @param principal JWT에서 추출된 사용자 principal
     * @param req       레이드 생성 요청 DTO
     * @return 생성된 레이드 응답 DTO (Location 헤더 포함)
     * @throws BusinessException 요청 값이 도메인 제약을 위반하는 경우
     * @since 2026-04-23
     */
    @PostMapping
    public ResponseEntity<RaidResponse> create(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final CreateRaidRequest req) {
        final RaidResponse res = this.raidLifecycleService.createCitizenRaid(principal.userId(), req);
        return ResponseEntity
                .created(URI.create("/api/v1/raids/" + res.raidId()))
                .body(res);
    }

    /**
     * 시민 레이드 정보를 수정한다 — creator 본인 또는 OFFICIAL 레이드는 RAID_MANAGER 가능하다.
     *
     * <p>인증/Guest 차단은 {@code @PreAuthorize}에서, resource-level 정책은
     * {@link RaidLifecycleService}가 {@code RaidAuthorization} 빈으로 위임 평가한다.</p>
     *
     * @param raidId         수정할 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @param req            수정 요청 DTO (null 필드는 변경 없음)
     * @return 200 OK + 수정된 레이드 응답
     * @since 2026-04-23
     */
    @PatchMapping("/{raidId}")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public RaidResponse update(
            @PathVariable final UUID raidId,
            final Authentication authentication,
            @Valid @RequestBody final UpdateRaidRequest req) {
        return this.raidLifecycleService.updateRaid(raidId, this.raidActorResolver.resolve(authentication), req);
    }

    /**
     * 레이드 취소를 요청한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * @param raidId         취소할 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재(ENG_001, 404), 권한 없음(ENG_003, 403),
     *                            취소 마감 경과(ENG_014)
     * @since 2026-04-30
     */
    @PostMapping("/{raidId}/cancellation-requests")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public ResponseEntity<Void> cancel(
            @PathVariable final UUID raidId,
            final Authentication authentication) {
        this.raidLifecycleService.cancelRaid(raidId, this.raidActorResolver.resolve(authentication));
        return ResponseEntity.noContent().build();
    }

    /**
     * 호스트가 cleanup 을 시작하고 첫 active QR 토큰을 발급한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * @param raidId         대상 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @return 발급된 active QR 세션 응답 (raw token 포함, 응답 1회 노출)
     * @throws BusinessException 레이드 미존재(ENG_001, 404), 권한 없음(ENG_003, 403),
     *                            활성화 시점 아님(ENG_013), 상태 전이 불가(ENG_002)
     * @since 2026-04-30
     */
    @PostMapping("/{raidId}/activation")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public HostQrSessionResponse activate(
            @PathVariable final UUID raidId,
            final Authentication authentication) {
        return this.raidLifecycleService.activateRaid(raidId, this.raidActorResolver.resolve(authentication));
    }

    /**
     * 호스트가 활성 QR 토큰을 재발급한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * @param raidId         대상 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @return 새 active QR 세션 응답 (raw token 포함, 응답 1회 노출)
     * @throws BusinessException 레이드 미존재(ENG_001, 404), 권한 없음(ENG_003, 403),
     *                            ACTIVE 상태 아님(ENG_009)
     * @since 2026-04-30
     */
    @PostMapping("/{raidId}/host-qr/reissue")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public HostQrSessionResponse reissueHostQr(
            @PathVariable final UUID raidId,
            final Authentication authentication) {
        return this.raidLifecycleService.reissueActiveQrToken(raidId, this.raidActorResolver.resolve(authentication));
    }

    /**
     * 레이드를 완료 처리한다 — CITIZEN 은 creator, OFFICIAL 은 creator 또는 RAID_MANAGER 만 가능하다.
     *
     * @param raidId         완료할 레이드 ID
     * @param authentication SecurityContext 의 Authentication
     * @return 204 No Content
     * @throws BusinessException 레이드 미존재(ENG_001, 404), 권한 없음(ENG_003, 403),
     *                            상태 전이 불가(ENG_002)
     * @since 2026-04-30
     */
    @PostMapping("/{raidId}/completion")
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public ResponseEntity<Void> complete(
            @PathVariable final UUID raidId,
            final Authentication authentication) {
        this.raidLifecycleService.completeRaid(raidId, this.raidActorResolver.resolve(authentication));
        return ResponseEntity.noContent().build();
    }
}
