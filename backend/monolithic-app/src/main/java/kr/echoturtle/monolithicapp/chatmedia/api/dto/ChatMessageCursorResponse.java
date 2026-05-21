package kr.echoturtle.monolithicapp.chatmedia.api.dto;

import java.util.List;

/**
 * 채팅 메시지 커서 페이지네이션 응답 DTO.
 *
 * <p>{@code nextCursor}가 null이면 마지막 페이지이다.
 * 클라이언트는 {@code hasNext}가 true인 경우 {@code nextCursor}를 다음 요청의 {@code cursor} 파라미터로 전달한다.</p>
 *
 * @param messages   메시지 목록 (ID 내림차순 — 최신순)
 * @param nextCursor 다음 페이지 조회 시 사용할 커서 (UUIDv7 문자열, 마지막 페이지이면 null)
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-04-23
 */
public record ChatMessageCursorResponse(
        List<ChatMessageResponse> messages,
        String nextCursor,
        boolean hasNext
) {

    /**
     * 커서 페이지네이션 응답을 생성한다.
     *
     * @param messages Service에서 pageSize+1건 fetch한 결과 목록
     * @param pageSize 클라이언트에 반환할 페이지 크기
     * @return 커서 페이지네이션 응답. {@code hasNext=true}이면 {@code nextCursor}가 non-null
     * @since 2026-04-23
     */
    public static ChatMessageCursorResponse of(final List<ChatMessageResponse> messages, final int pageSize) {
        // pageSize+1건 fetch로 다음 페이지 존재 여부를 판별하고, 초과분을 잘라낸다.
        final boolean hasNext = messages.size() > pageSize;
        final List<ChatMessageResponse> content = hasNext ? messages.subList(0, pageSize) : messages;
        final String nextCursor = hasNext ? content.get(content.size() - 1).messageId() : null;
        return new ChatMessageCursorResponse(content, nextCursor, hasNext);
    }
}
