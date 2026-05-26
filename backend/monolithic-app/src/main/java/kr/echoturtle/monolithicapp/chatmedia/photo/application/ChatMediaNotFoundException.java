package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;

/**
 * 로컬 디스크에서 채팅 사진 파일을 찾을 수 없을 때 던지는 예외.
 *
 * <p>{@link BusinessException} 을 상속하여 {@code GlobalExceptionHandler} 가 RFC 9457 ProblemDetail
 * (HTTP 404, code {@code CHAT_012}) 로 응답하도록 한다.</p>
 *
 * @since 2026-05
 */
public class ChatMediaNotFoundException extends BusinessException {

    /**
     * 누락된 storage key 를 상세 메시지에 포함하여 예외를 생성한다.
     *
     * @param storageKey 디스크 base 디렉토리 기준 상대경로 키
     */
    public ChatMediaNotFoundException(final String storageKey) {
        super(ChatErrorCode.PHOTO_NOT_FOUND, "채팅 사진 파일 미존재 — key=" + storageKey);
    }
}
