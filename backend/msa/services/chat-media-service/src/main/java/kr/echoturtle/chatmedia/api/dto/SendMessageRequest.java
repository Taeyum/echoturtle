package kr.echoturtle.chatmedia.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 레이드 경로 기반 채팅 메시지 전송 요청 DTO.
 *
 * <p>raidId 는 path parameter({@code /api/v1/chat/raids/{raidId}/messages}) 에서 전달되므로
 * 본 record 에 포함하지 않는다. content 는 1자 이상 500자 이하여야 한다.</p>
 *
 * @param content 메시지 본문 (1자 이상 500자 이하)
 * @since 2026-05-18
 */
public record SendMessageRequest(

        @NotBlank(message = "메시지 내용을 입력해주세요")
        @Size(max = 500, message = "메시지는 500자를 초과할 수 없습니다")
        String content
) {
}
