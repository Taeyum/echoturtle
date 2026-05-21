package kr.echoturtle.engagement.application.dto;

/**
 * 참여 공유 카드 응답 DTO.
 *
 * <p>인증이 없는 공개 endpoint {@code GET /api/v1/participations/{id}/share-card} 에서 반환한다.
 * 프론트엔드가 SNS 공유용 이미지 카드를 렌더링할 때 사용한다.</p>
 *
 * @param participantNickname 참여자 닉네임 (미설정이면 null)
 * @param shareImageUrl       공유 카드 이미지 URL (레이드 active_qr_url; 없으면 null)
 * @since 2026-05-17
 */
public record ShareCardResponse(
        String participantNickname,
        String shareImageUrl
) {}
