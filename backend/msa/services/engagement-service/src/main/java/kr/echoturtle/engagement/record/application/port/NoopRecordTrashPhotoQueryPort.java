package kr.echoturtle.engagement.record.application.port;

import kr.echoturtle.engagement.domain.TrashReportType;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * {@link RecordTrashPhotoQueryPort} 의 no-op 기본 구현체.
 *
 * <p>chat-media-service HTTP adapter 미연동 구간에서 동작하는 placeholder 구현이다.
 * 항상 빈 목록을 반환하므로 photo endpoint 는 빈 photos 배열로 응답한다.
 * chat-media-service 연동 완료 시 본 빈을 {@code @Primary} 로 교체한다.</p>
 *
 * @since 2026-05-14
 */
@Slf4j
@Component
public class NoopRecordTrashPhotoQueryPort implements RecordTrashPhotoQueryPort {

    /**
     * {@inheritDoc}
     *
     * <p>항상 빈 페이지를 반환한다 — chat-media-service HTTP adapter 미연동 구간의 placeholder.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @param cursor    커서 (사용 안 함)
     * @param size      페이지 크기 (사용 안 함)
     * @return 빈 페이지
     * @since 2026-05-14
     */
    @Override
    public RecordTrashPhotoPage query(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size
    ) {
        log.debug("NoopRecordTrashPhotoQueryPort.query — raidId={}, trashType={}", raidId, trashType);
        return new RecordTrashPhotoPage(List.of(), null, false);
    }

    /**
     * {@inheritDoc}
     *
     * <p>항상 0 을 반환한다 — chat-media-service HTTP adapter 미연동 구간의 placeholder.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @return 0
     * @since 2026-05-14
     */
    @Override
    public long count(final UUID raidId, final TrashReportType trashType) {
        return 0L;
    }
}
