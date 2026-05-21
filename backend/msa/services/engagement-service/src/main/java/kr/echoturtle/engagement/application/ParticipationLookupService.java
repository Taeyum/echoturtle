package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.api.dto.UnifiedParticipationResponse;
import kr.echoturtle.engagement.application.dto.ShareCardResponse;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 참여 단건 조회 서비스 — raid context 외부 path 에서 사용한다.
 *
 * <p>{@link EngagementParticipationRepository} 로 참여를 조회하고
 * {@link UserLookupPort} 를 통해 user-service 에서 사용자 요약을 join 하여
 * {@link UnifiedParticipationResponse} 를 반환한다.</p>
 *
 * <p>user-service 응답 불능 시 {@link UserSummaryView} 는 null 로 처리하여
 * 참여 정보 자체는 정상 반환한다 (Best-effort degradation).</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipationLookupService {

    private final EngagementParticipationRepository participationRepository;
    private final RaidRepository raidRepository;
    private final UserLookupPort userLookupPort;

    /**
     * 참여 ID 로 참여 단건을 조회하고 사용자 요약을 join 하여 반환한다.
     *
     * <p>본인 또는 해당 레이드 creator 만 조회할 수 있다.
     * 그 외 요청자는 {@link EngagementErrorCode#FORBIDDEN} 예외가 발생한다.</p>
     *
     * @param participationId 조회할 참여 ID
     * @param requesterId     요청자 사용자 ID
     * @return 참여 통합 응답 DTO
     * @throws BusinessException 참여 미존재 (ENG_006), 권한 없음 (ENG_003)
     * @since 2026-05-17
     */
    public UnifiedParticipationResponse findById(final UUID participationId, final UUID requesterId) {
        Objects.requireNonNull(participationId, "participationId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");

        final EngagementParticipation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));

        this.verifyOwnerOrCreator(participation, requesterId);

        final UnifiedParticipationResponse.UserSummary userSummary = this.lookupUser(participation.getUserId());
        return UnifiedParticipationResponse.from(participation, userSummary);
    }

    /**
     * 참여 ID 로 공유 카드 정보를 조회한다.
     *
     * <p>권한 검증 없이 공개 접근을 허용한다.
     * 참여자 닉네임은 user-service 응답 불능 시 null 로 처리된다.
     * shareImageUrl 은 레이드의 {@code active_qr_url} 을 사용하며, 없으면 null 이다.</p>
     *
     * @param participationId 조회할 참여 ID
     * @return 공유 카드 응답 DTO
     * @throws BusinessException 참여 미존재 (ENG_006)
     * @since 2026-05-17
     */
    public ShareCardResponse findShareCard(final UUID participationId) {
        Objects.requireNonNull(participationId, "participationId must not be null");

        final EngagementParticipation participation = this.participationRepository.findById(participationId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.PARTICIPATION_NOT_FOUND));

        final String participantNickname = this.lookupNickname(participation.getUserId());

        final String shareImageUrl = this.raidRepository.findById(participation.getRaidId())
                .map(Raid::getActiveQrUrl)
                .orElse(null);

        return new ShareCardResponse(participantNickname, shareImageUrl);
    }

    // ─── 내부 유틸리티 ──────────────────────────────────────────────────────────

    private void verifyOwnerOrCreator(final EngagementParticipation participation, final UUID requesterId) {
        if (requesterId.equals(participation.getUserId())) {
            return;
        }
        final boolean isCreator = this.raidRepository.findById(participation.getRaidId())
                .map(raid -> requesterId.equals(raid.getCreatorId()))
                .orElse(false);
        if (!isCreator) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
    }

    private UnifiedParticipationResponse.UserSummary lookupUser(final UUID userId) {
        final UserLookupResult result = this.userLookupPort.findAllByIds(List.of(userId));
        if (result instanceof UserLookupResult.UpstreamDown upstreamDown) {
            log.warn("user-service 조회 실패 — userId={}, cause={}", userId, upstreamDown.cause().getMessage());
            return null;
        }
        final Map<UUID, UserSummaryView> summaries = ((UserLookupResult.Ok) result).summaries();
        final UserSummaryView view = summaries.get(userId);
        if (view == null) {
            return null;
        }
        return new UnifiedParticipationResponse.UserSummary(
                view.id(), view.accountState(), view.role(), view.nickname());
    }

    private String lookupNickname(final UUID userId) {
        final UserLookupResult result = this.userLookupPort.findAllByIds(List.of(userId));
        if (result instanceof UserLookupResult.UpstreamDown) {
            return null;
        }
        final Map<UUID, UserSummaryView> summaries = ((UserLookupResult.Ok) result).summaries();
        final UserSummaryView view = summaries.get(userId);
        return view != null ? view.nickname() : null;
    }
}
