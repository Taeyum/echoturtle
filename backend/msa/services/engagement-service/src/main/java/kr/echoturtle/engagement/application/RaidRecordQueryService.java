package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 완료된 레이드 기록 조회 서비스 — Official/Citizen 레이드 기록 read 를 담당한다.
 *
 * <p>공개 endpoint (auth_contract = public + optional auth context) 를 지원하며,
 * RAID_ONLY 가시성 필터링을 requesterId/requesterRole 기반으로 수행한다.</p>
 *
 * <p>photo page 소스가 chat-media-service remote API 가 되는 경우,
 * JPA read transaction 안에서 remote call 을 수행하지 않는다.
 * raid validation/participation snapshot 조회와 photo page remote query 를 분리한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class RaidRecordQueryService {

    /** RAID_ONLY 가시성 값 — wire string 기준. */
    public static final String RAID_ONLY_VISIBILITY = "RAID_ONLY";

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;

    /**
     * 지정 유형의 완료된 레이드를 페이지 단위로 조회한다.
     *
     * <p>기본 정렬은 {@code scheduledAt DESC} 이며, 호출자가 {@code Pageable} 로 재정의할 수 있다.
     * 결과는 {@link RaidStatus#COMPLETED} 상태의 레이드만 포함한다.</p>
     *
     * @param raidType 조회할 레이드 유형
     * @param pageable 페이지 설정 (정렬·크기 포함)
     * @return 완료된 레이드 페이지
     * @since 2026-05-17
     */
    public Page<Raid> findCompletedByType(final RaidType raidType, final Pageable pageable) {
        Objects.requireNonNull(raidType, "raidType must not be null");
        Objects.requireNonNull(pageable, "pageable must not be null");
        return this.raidRepository.findByRaidTypeAndStatus(raidType, RaidStatus.COMPLETED, pageable);
    }

    /**
     * 완료된 official 레이드를 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @return COMPLETED 상태의 OFFICIAL 레이드 엔티티
     * @throws BusinessException 레이드 미존재 또는 official/COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    public Raid findOfficialCompleted(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.raidRepository.findById(raidId)
                .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
                .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
    }

    /**
     * 완료된 citizen 레이드를 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @return COMPLETED 상태의 CITIZEN 레이드 엔티티
     * @throws BusinessException 레이드 미존재 또는 citizen/COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    public Raid findCitizenCompleted(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.raidRepository.findById(raidId)
                .filter(it -> it.getRaidType() == RaidType.CITIZEN)
                .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
    }

    /**
     * RAID_ONLY 가시성 항목을 읽을 수 있는 요청자인지 판단한다.
     *
     * <p>판단 기준 (auth_contract = public + optional auth context):
     * <ul>
     *   <li>ADMIN/SUPER_ADMIN 역할 — 무조건 포함</li>
     *   <li>raid 호스트 (creatorId 일치) — 포함</li>
     *   <li>active participation 보유자 (APPLIED/VERIFIED) — 포함</li>
     *   <li>그 외 (anonymous, GuestPrincipal, 비참여 USER) — 제거</li>
     * </ul>
     * </p>
     *
     * @param raid          조회 대상 레이드
     * @param requesterId   요청자 사용자 ID (anonymous 면 null 허용)
     * @param requesterRole 요청자 역할 (anonymous 면 null 허용)
     * @return RAID_ONLY 항목을 읽을 수 있으면 true
     * @since 2026-05-11
     */
    public boolean canReadRaidOnly(
            final Raid raid,
            final UUID requesterId,
            final String requesterRole) {
        if (isAdminRole(requesterRole)) {
            return true;
        }
        if (requesterId == null) {
            return false;
        }
        if (requesterId.equals(raid.getCreatorId())) {
            return true;
        }
        return this.participationRepository.findByRaidIdAndUserId(raid.getId(), requesterId)
                .map(EngagementParticipation::isActive)
                .orElse(false);
    }

    /**
     * 완료된 official 레이드의 존재만을 검증한다 — fail-fast 검증용.
     *
     * @param raidId 검증할 레이드 ID
     * @throws BusinessException 레이드 미존재 또는 official/COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-11
     */
    public void validateOfficialCompleted(final UUID raidId) {
        this.raidRepository.findById(raidId)
                .filter(it -> it.getRaidType() == RaidType.OFFICIAL)
                .filter(it -> it.getStatus() == RaidStatus.COMPLETED)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
    }

    /**
     * 완료된 레이드의 활성 참여자 목록을 조회한다 — 레이드 기록 단건 조회 상세용.
     *
     * @param raidId   레이드 ID
     * @param statuses 집계 대상 상태 목록
     * @return 참여 엔티티 목록
     * @since 2026-05-11
     */
    public List<EngagementParticipation> findParticipants(
            final UUID raidId,
            final List<kr.echoturtle.engagement.domain.ParticipationStatus> statuses) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        return this.participationRepository.findByRaidIdAndStatusIn(raidId, statuses);
    }

    private static boolean isAdminRole(final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }
}
