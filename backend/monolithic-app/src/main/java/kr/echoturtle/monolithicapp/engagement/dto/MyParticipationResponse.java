package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * GET /api/v1/users/me/participations 전용 응답 DTO.
 *
 * <p>{@code description}은 BR-RAID-007 기준 자동 생성:
 * {@link ActorState#GUEST} → "비회원 참여 — 보상 제외",
 * {@link ActorState#REGISTERED} → "회원 참여 — 보상 지급".</p>
 *
 * @param id                  참여 ID
 * @param raidId              레이드 ID
 * @param raid                레이드 요약 정보
 * @param userId              사용자 ID
 * @param actorStateAtCreation 참여 시점 계정 상태
 * @param status              참여 상태
 * @param appliedAt           신청 일시
 * @param verifiedAt          QR 인증 일시
 * @param completedAt         정산 완료 일시
 * @param cancelledAt         취소 일시
 * @param earnedPoints        획득 포인트 (REGISTERED 회원만 non-null)
 * @param description         보상 설명 (BR-RAID-007 자동 생성)
 * @since 2026-04-23
 */
public record MyParticipationResponse(
        UUID id,
        UUID raidId,
        RaidSummary raid,
        UUID userId,
        ActorState actorStateAtCreation,
        ParticipationStatus status,
        OffsetDateTime appliedAt,
        OffsetDateTime verifiedAt,
        OffsetDateTime completedAt,
        OffsetDateTime cancelledAt,
        Integer earnedPoints,
        String description
) {

    /**
     * 레이드 요약 정보 — MyParticipationResponse 전용 중첩 record.
     *
     * @param raidId 레이드 ID
     * @param title  레이드 제목
     * @param status 레이드 상태
     * @param type   레이드 유형
     * @since 2026-04-23
     */
    public record RaidSummary(UUID raidId, String title, RaidStatus status, RaidType type) {
    }
}
