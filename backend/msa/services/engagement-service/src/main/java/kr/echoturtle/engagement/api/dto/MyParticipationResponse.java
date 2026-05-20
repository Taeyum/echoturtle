package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code GET /api/v1/users/me/participations} 및 {@code GET /api/v1/participations/my} 전용 응답 DTO.
 *
 * <p>monolithic-app 의 동일 path 응답과 byte-equal shape 를 보장한다. 단순 참여 row 변환을
 * 넘어 {@link RaidSummary} nested object 와 {@code earnedPoints} / {@code description} 을
 * 함께 적재한다.</p>
 *
 * <p>{@code description} 은 BR-RAID-007 기준 자동 생성된다:
 * GUEST 는 \"비회원 참여 - 경험치 지급 없음\", REGISTERED 는 적립 포인트에 따라
 * \"참여 신청 + QR 인증 보상 지급\" (25+) / \"참여 신청 보상 지급\" (5+) /
 * \"회원 참여 - 경험치 지급 이력 없음\" (0) 으로 분기한다.</p>
 *
 * @param id                   참여 ID
 * @param raidId               레이드 ID
 * @param raid                 레이드 요약 정보
 * @param userId               사용자 ID
 * @param actorStateAtCreation 참여 시점 계정 상태
 * @param status               참여 상태
 * @param appliedAt            신청 일시
 * @param verifiedAt           QR 인증 일시
 * @param completedAt          정산 완료 일시
 * @param cancelledAt          취소 일시
 * @param earnedPoints         획득 포인트 (REGISTERED 만 non-null, GUEST 는 null)
 * @param description          보상 설명 (BR-RAID-007 자동 생성)
 * @since 2026-05-20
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
     * 레이드 요약 정보 — {@link MyParticipationResponse} 전용 중첩 record.
     *
     * @param raidId 레이드 ID
     * @param title  레이드 제목
     * @param status 레이드 상태
     * @param type   레이드 유형
     * @since 2026-05-20
     */
    public record RaidSummary(UUID raidId, String title, RaidStatus status, RaidType type) {
    }
}
