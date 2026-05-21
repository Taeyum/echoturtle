package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * QR 인증 공유 카드 응답 DTO.
 *
 * <p>비회원도 접근 가능한 공개 공유 카드 데이터를 담는다.</p>
 *
 * @param participationId 참여 ID
 * @param raidId          레이드 ID
 * @param raidTitle       레이드 제목
 * @param raidLocationName 레이드 장소명
 * @param userDisplayName 참여자 표시 이름
 * @param verifiedAt      QR 인증 일시
 * @param shareImageUrl   공유 이미지 URL
 * @since 2026-04-23
 */
public record ShareCardResponse(
        UUID participationId,
        UUID raidId,
        String raidTitle,
        String raidLocationName,
        String userDisplayName,
        OffsetDateTime verifiedAt,
        String shareImageUrl
) {
}
