package kr.echoturtle.chatmedia.api.dto;

import java.util.List;

/**
 * 채팅 메시지 cursor pagination 응답 DTO.
 *
 * <p>messages 리스트에는 page size 이하의 메시지가 담기며,
 * hasNext 가 true 이면 nextCursor 를 사용해 다음 페이지를 요청할 수 있다.
 * hasNext 가 false 이면 nextCursor 는 null 이다.</p>
 *
 * @param messages   조회된 채팅 메시지 목록
 * @param nextCursor 다음 페이지 요청 시 사용할 커서 (마지막 메시지의 messageId), 없으면 null
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-05-12
 */
public record ChatMessageCursorResponse(
        List<ChatMessageResponse> messages,
        String nextCursor,
        boolean hasNext
) {

    /**
     * fetchSize = pageSize + 1 로 조회한 결과에서 cursor pagination 응답을 생성한다.
     *
     * <p>결과가 pageSize 초과이면 마지막 원소를 제거하고 nextCursor 를 설정한다.</p>
     *
     * @param messages page + 1 로 fetch 한 메시지 목록
     * @param pageSize 요청 page size
     * @return cursor pagination 응답
     */
    public static ChatMessageCursorResponse of(final List<ChatMessageResponse> messages, final int pageSize) {
        if (messages.size() > pageSize) {
            final List<ChatMessageResponse> page = messages.subList(0, pageSize);
            final String nextCursor = page.get(pageSize - 1).messageId();
            return new ChatMessageCursorResponse(page, nextCursor, true);
        }
        return new ChatMessageCursorResponse(messages, null, false);
    }
}
