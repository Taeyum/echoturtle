package kr.echoturtle.engagement.record.infrastructure;

import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LivePhotosResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LiveStatsResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.PhotoItemView;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.TrashTypeCountView;
import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.record.application.RawPhotoView;
import kr.echoturtle.engagement.record.application.port.RecordTrashPhotoQueryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * robot-collection-service 의 trash detection 데이터를 record 사진 응답으로 노출하는 adapter.
 *
 * <p>OFFICIAL raid record 페이지의 종류별 사진 endpoint 가
 * IoT robot 이 검출한 trash_detection 의 image_url 을 사용한다.
 * {@link RobotCollectionLiveTrashPort} 의 {@code fetchLivePhotos} / {@code fetchLiveStats}
 * 결과를 {@link RawPhotoView} 형식으로 변환한다.</p>
 *
 * <p>{@link RecordTrashPhotoQueryPort.RecordTrashPhotoPage#nextCursor} 는 항상 null,
 * {@code hasNext} 는 size 초과 여부로 판정한다 — Phase 1 cursor pagination 미지원.
 * trash_detection 은 일반적으로 raid 당 수십~수백 건이라 단일 페이지로 충분하다.</p>
 *
 * @since 2026-05-21
 */
@Slf4j
@Primary
@Component
@RequiredArgsConstructor
public class RobotCollectionRecordTrashPhotoAdapter implements RecordTrashPhotoQueryPort {

    /** robot-collection 측 photos endpoint 의 최대 size 한계 — 50 건. */
    private static final int UPSTREAM_MAX_SIZE = 50;

    private final RobotCollectionLiveTrashPort robotCollectionLiveTrashPort;

    @Override
    public RecordTrashPhotoPage query(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size
    ) {
        final int classId = trashType.ordinal();
        final int requestedSize = Math.min(size, UPSTREAM_MAX_SIZE);
        final LivePhotosResult result = this.robotCollectionLiveTrashPort
                .fetchLivePhotos(raidId, classId, requestedSize);

        if (!(result instanceof LivePhotosResult.Ok ok)) {
            log.debug("record trash photo upstream not found — raidId={}, trashType={}",
                    raidId, trashType);
            return new RecordTrashPhotoPage(List.of(), null, false);
        }

        final List<RawPhotoView> views = ok.photos().stream()
                .map(RobotCollectionRecordTrashPhotoAdapter::toRawPhotoView)
                .toList();
        return new RecordTrashPhotoPage(views, null, false);
    }

    @Override
    public long count(final UUID raidId, final TrashReportType trashType) {
        final LiveStatsResult result = this.robotCollectionLiveTrashPort.fetchLiveStats(raidId);
        if (!(result instanceof LiveStatsResult.Ok ok)) {
            return 0L;
        }
        final int classId = trashType.ordinal();
        return ok.collectionByType().stream()
                .filter(v -> v.classId() == classId)
                .mapToLong(TrashTypeCountView::count)
                .sum();
    }

    private static RawPhotoView toRawPhotoView(final PhotoItemView photo) {
        return new RawPhotoView(
                photo.detectionId().toString(),
                photo.imageUrl(),
                "image/jpeg",
                "PUBLIC",
                photo.observedAt().toInstant()
        );
    }
}
