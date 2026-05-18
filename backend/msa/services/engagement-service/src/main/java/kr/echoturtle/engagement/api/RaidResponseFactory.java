package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.api.dto.UnifiedRaidResponse;
import kr.echoturtle.engagement.application.port.ParticipantCountPort;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 레이드 통합 응답 생성 팩토리.
 *
 * <p>레이드 목록을 입력받아 creator UUID 를 수집한 뒤
 * {@link UserLookupPort#findAllByIds} 를 1회만 호출하여 N+1 을 방지한다.
 * user-service 응답 불능 시 닉네임 없이 응답을 조합하여 partial degradation 으로 처리한다.</p>
 *
 * <p>API 계층에 위치하여 {@link UnifiedRaidResponse} DTO 조합 책임을 담당한다.
 * 참여자 수 집계는 {@link ParticipantCountPort} 를 통해 infrastructure 에 위임한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaidResponseFactory {

    private static final List<ParticipationStatus> ACTIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED);

    private final UserLookupPort userLookupPort;
    private final ParticipantCountPort participantCountPort;

    /**
     * 레이드 목록을 통합 응답 DTO 목록으로 변환한다.
     *
     * <p>레이드 목록에서 creatorId UUID 를 수집하고 배치 참여자 수를 집계한 뒤,
     * user-service 를 1회 호출하여 사용자 닉네임을 조합한다.
     * user-service 가 응답 불능이면 creatorNickname=null 로 응답한다.</p>
     *
     * @param raids 변환할 레이드 목록
     * @param now   만료 판정 기준 시각
     * @return 통합 레이드 응답 DTO 목록 (입력 순서 유지)
     */
    public List<UnifiedRaidResponse> toUnifiedResponseList(
            final List<Raid> raids,
            final OffsetDateTime now) {
        Objects.requireNonNull(raids, "raids must not be null");
        Objects.requireNonNull(now, "now must not be null");

        if (raids.isEmpty()) {
            return List.of();
        }

        // 1. creator UUID 수집
        Set<UUID> creatorIds = raids.stream()
                .map(Raid::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // 2. 배치 참여자 수 집계
        List<UUID> raidIds = raids.stream().map(Raid::getId).toList();
        Map<UUID, Long> participantCounts = this.participantCountPort
                .countByRaidIds(raidIds, ACTIVE_STATUSES);

        // 3. user-service 1회 배치 조회 (N+1 방지)
        Map<UUID, UserSummaryView> userMap = this.lookupUsers(List.copyOf(creatorIds));

        // 4. 응답 조합
        return raids.stream()
                .map(raid -> {
                    int count = participantCounts.getOrDefault(raid.getId(), 0L).intValue();
                    String creatorNickname = raid.getCreatorId() != null
                            ? userMap.getOrDefault(raid.getCreatorId(), null) != null
                                    ? userMap.get(raid.getCreatorId()).nickname()
                                    : null
                            : null;
                    return UnifiedRaidResponse.from(raid, count, creatorNickname, now);
                })
                .toList();
    }

    /**
     * 단일 레이드를 통합 응답 DTO 로 변환한다.
     *
     * <p>creator 닉네임을 단건 배치 조회로 조합한다.</p>
     *
     * @param raid             변환할 레이드
     * @param participantCount 현재 참여자 수
     * @param now              만료 판정 기준 시각
     * @return 통합 레이드 응답 DTO
     */
    public UnifiedRaidResponse toUnifiedResponse(
            final Raid raid,
            final int participantCount,
            final OffsetDateTime now) {
        Objects.requireNonNull(raid, "raid must not be null");
        Objects.requireNonNull(now, "now must not be null");

        String creatorNickname = null;
        if (raid.getCreatorId() != null) {
            Map<UUID, UserSummaryView> userMap = this.lookupUsers(List.of(raid.getCreatorId()));
            UserSummaryView view = userMap.get(raid.getCreatorId());
            creatorNickname = view != null ? view.nickname() : null;
        }
        return UnifiedRaidResponse.from(raid, participantCount, creatorNickname, now);
    }

    private Map<UUID, UserSummaryView> lookupUsers(final List<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        UserLookupResult result = this.userLookupPort.findAllByIds(userIds);
        return switch (result) {
            case UserLookupResult.Ok ok -> ok.summaries();
            case UserLookupResult.UpstreamDown down -> {
                log.warn("user-service 응답 불능 — 닉네임 없이 응답 조합 진행. cause={}",
                        down.cause() != null ? down.cause().getMessage() : "unknown");
                yield Map.of();
            }
        };
    }
}
