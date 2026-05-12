package kr.echoturtle.engagement.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 참여 관련 요청 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class ParticipationRequest {

    private ParticipationRequest() {}

    /**
     * 참여 신청 요청 DTO.
     *
     * <p>raidId 는 path variable 로 전달하므로 body 에서 제거한다.</p>
     *
     * @since 2026-05-11
     */
    public record Apply() {}

    /**
     * QR 코드 인증 요청 DTO.
     *
     * @param qrTokenHash QR 토큰 해시 (필수)
     * @since 2026-05-11
     */
    public record Verify(
            @NotBlank String qrTokenHash
    ) {}
}
