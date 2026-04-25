package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import java.util.List;

/**
 * 사진 커서 페이지네이션 응답 DTO.
 *
 * <p>{@code nextCursor}가 null이면 마지막 페이지이다.
 * 클라이언트는 {@code hasNext}가 true인 경우 {@code nextCursor}를 다음 요청의 {@code cursor} 파라미터로 전달한다.</p>
 *
 * @param photos     사진 목록 (ID 내림차순 — 최신순)
 * @param nextCursor 다음 페이지 조회 시 사용할 커서 (UUIDv7 문자열, 마지막 페이지이면 null)
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-04-23
 */
public record PhotoCursorResponse(
        List<PhotoResponse> photos,
        String nextCursor,
        boolean hasNext
) {

    /**
     * 커서 페이지네이션 응답을 생성한다.
     *
     * @param photos   Service에서 pageSize+1건 fetch한 결과 목록
     * @param pageSize 클라이언트에 반환할 페이지 크기
     * @return 커서 페이지네이션 응답. {@code hasNext=true}이면 {@code nextCursor}가 non-null
     * @since 2026-04-23
     */
    public static PhotoCursorResponse of(final List<PhotoResponse> photos, final int pageSize) {
        final boolean hasNext = photos.size() > pageSize;
        final List<PhotoResponse> content = hasNext ? photos.subList(0, pageSize) : photos;
        final String nextCursor = hasNext ? content.get(content.size() - 1).photoId().toString() : null;
        return new PhotoCursorResponse(content, nextCursor, hasNext);
    }
}
