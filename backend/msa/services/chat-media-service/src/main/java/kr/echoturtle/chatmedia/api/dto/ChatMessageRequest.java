package kr.echoturtle.chatmedia.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * 채팅 메시지 전송 요청 DTO.
 *
 * <p>raidId 는 path parameter 로 전달되므로 DTO 에는 포함하지 않는다.
 * content 는 1자 이상 500자 이하여야 한다.</p>
 *
 * @param raidId  메시지를 전송할 레이드 ID
 * @param content 메시지 본문
 * @since 2026-05-12
 */
public record ChatMessageRequest(

        UUID raidId,

        @NotBlank(message = "메시지 내용을 입력해주세요")
        @Size(max = 500, message = "메시지는 500자를 초과할 수 없습니다")
        String content
) {
}
