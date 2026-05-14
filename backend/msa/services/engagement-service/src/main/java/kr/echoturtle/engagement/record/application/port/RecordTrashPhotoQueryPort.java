package kr.echoturtle.engagement.record.application.port;

import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.record.application.RawPhotoView;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 종류별 사진 cursor pagination 조회 port.
 *
 * <p>engagement 도메인이 chat-media 도메인의 영속 구현에 직접 의존하지 않도록 격리한다.
 * chat-media-service 의 내부 HTTP API 또는 프로젝션 snapshot 을 adapter 로 구현한다.</p>
 *
 * <p>port 의 결과는 {@link RawPhotoView} 목록으로 반환되며,
 * visibility 필터링은 service 계층에서 수행한다.</p>
 *
 * @since 2026-05-14
 */
public interface RecordTrashPhotoQueryPort {

    /**
     * 종류별 사진 cursor pagination 페이지를 조회한다.
     *
     * <p>size + 1 건을 fetch 하여 hasNext 를 판정하는 책임은 adapter 에 있다.
     * adapter 가 {@code hasNext=true} 일 때 반환 목록 크기가 size 와 같도록 보장해야 한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @param cursor    마지막 link ID (UUIDv7 String). null 이면 첫 페이지
     * @param size      페이지 크기 (1..50)
     * @return cursor pagination 결과 페이지
     * @since 2026-05-14
     */
    RecordTrashPhotoPage query(UUID raidId, TrashReportType trashType, @Nullable String cursor, int size);

    /**
     * 종류별 link 총 개수를 반환한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @return link 총 개수
     * @since 2026-05-14
     */
    long count(UUID raidId, TrashReportType trashType);

    /**
     * cursor pagination 결과 페이지.
     *
     * @param photos     조회된 사진 view 목록 (최대 size 건)
     * @param nextCursor 다음 페이지 커서 (hasNext=false 이면 null)
     * @param hasNext    다음 페이지 존재 여부
     * @since 2026-05-14
     */
    record RecordTrashPhotoPage(
            List<RawPhotoView> photos,
            @Nullable String nextCursor,
            boolean hasNext
    ) {
    }
}
