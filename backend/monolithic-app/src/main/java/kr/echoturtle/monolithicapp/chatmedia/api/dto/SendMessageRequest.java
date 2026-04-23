package kr.echoturtle.monolithicapp.chatmedia.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 채팅 메시지 전송 요청 DTO.
 *
 * @param content 메시지 본문 (1자 이상, 500자 이하)
 * @since 2026-04-23
 */
public record SendMessageRequest(

        @NotBlank(message = "메시지 내용을 입력해주세요")
        @Size(max = 500, message = "메시지는 500자를 초과할 수 없습니다")
        String content
) {
}
