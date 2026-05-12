package kr.echoturtle.chatmedia.api.dto;

import java.util.List;

/**
 * 사진 cursor pagination 응답 DTO.
 *
 * <p>photos 리스트에는 page size 이하의 사진이 담기며,
 * hasNext 가 true 이면 nextCursor 를 사용해 다음 페이지를 요청할 수 있다.
 * hasNext 가 false 이면 nextCursor 는 null 이다.</p>
 *
 * @param photos     조회된 사진 목록
 * @param nextCursor 다음 페이지 요청 시 사용할 커서 (마지막 사진의 photoId), 없으면 null
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-05-12
 */
public record PhotoCursorResponse(
        List<PhotoResponse> photos,
        String nextCursor,
        boolean hasNext
) {

    /**
     * 첫 페이지이거나 마지막 페이지인 경우의 응답을 생성한다.
     *
     * <p>fetchSize = pageSize + 1 로 조회한 결과에서 hasNext 를 판정한다.
     * 결과가 pageSize 초과이면 마지막 원소를 제거하고 nextCursor 를 설정한다.</p>
     *
     * @param photos   page + 1 로 fetch 한 사진 목록
     * @param pageSize 요청 page size
     * @return cursor pagination 응답
     */
    public static PhotoCursorResponse of(final List<PhotoResponse> photos, final int pageSize) {
        if (photos.size() > pageSize) {
            final List<PhotoResponse> page = photos.subList(0, pageSize);
            final String nextCursor = page.get(pageSize - 1).photoId();
            return new PhotoCursorResponse(page, nextCursor, true);
        }
        return new PhotoCursorResponse(photos, null, false);
    }
}
