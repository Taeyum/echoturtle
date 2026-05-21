package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.TrashPhoto;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * {@link RecordPhotoQueryPort} 의 chatmedia 측 구현체.
 *
 * <p>trash_photos collection 에서 cursor pagination 으로 link 를 조회하고,
 * photoId 기준 batch fetch 로 N+1 을 회피하여 chat photos collection 의 metadata 를 합산한다.
 * photo metadata 가 누락된 link (photo 삭제 등) 는 결과에서 제외하고 warn 로그를 남긴다.</p>
 *
 * <p>본 adapter 는 MongoDB 만 사용하므로 {@code @Transactional} 을 적용하지 않는다 —
 * project 에 {@code MongoTransactionManager} 가 미설정 상태라 JPA 어노테이션은 효과가 없다.</p>
 *
 * @since 2026-05-09
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordPhotoQueryAdapter implements RecordPhotoQueryPort {

    private final TrashPhotoRepository trashPhotoRepository;
    private final PhotoRepository photoRepository;

    /**
     * 종류별 사진 cursor pagination 페이지를 조회한다.
     *
     * <p>{@code size + 1} 건을 fetch 하여 hasNext 를 판정하고 초과분은 결과에서 제거한다.
     * photo metadata 누락 link 는 건너뛰며 warn 로그를 남긴다.
     * visibility 는 wire string ({@code PhotoVisibility#name()}) 으로 변환되어 노출된다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @param cursor    마지막 link ID (UUIDv7 String). null 이면 첫 페이지
     * @param size      페이지 크기 (1..50)
     * @return cursor pagination 결과
     * @since 2026-05-09
     */
    @Override
    public RecordTrashPhotoPage query(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size
    ) {
        final List<TrashPhoto> fetched = this.fetchLinks(raidId, trashType, cursor, size);

        final boolean hasNext = fetched.size() > size;
        final List<TrashPhoto> links = hasNext ? fetched.subList(0, size) : fetched;

        if (links.isEmpty()) {
            return new RecordTrashPhotoPage(List.of(), null, false);
        }

        final List<String> photoIds = links.stream()
                .map(TrashPhoto::getPhotoId)
                .toList();

        final Map<String, Photo> photoMap = this.photoRepository.findAllById(photoIds).stream()
                .collect(Collectors.toMap(Photo::getId, Function.identity()));

        final List<RecordTrashPhotoView> views = new ArrayList<>(links.size());
        for (final TrashPhoto link : links) {
            final Photo photo = photoMap.get(link.getPhotoId());
            if (photo == null) {
                log.warn("trash photo link 의 photo 미존재 — linkId={}, photoId={}, raidId={}, trashType={}",
                        link.getId(), link.getPhotoId(), raidId, trashType);
                continue;
            }
            views.add(new RecordTrashPhotoView(
                    link.getId(),
                    photo.getId(),
                    photo.getObjectKey(),
                    photo.getContentType(),
                    photo.getVisibility() != null ? photo.getVisibility().name() : null,
                    photo.getUploadedAt(),
                    link.getLinkedAt()
            ));
        }

        final String nextCursor = hasNext ? links.get(links.size() - 1).getId() : null;
        return new RecordTrashPhotoPage(List.copyOf(views), nextCursor, hasNext);
    }

    /**
     * 종류별 link 총 개수를 반환한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @return link 총 개수
     * @since 2026-05-09
     */
    @Override
    public long count(final UUID raidId, final TrashReportType trashType) {
        return this.trashPhotoRepository.countByRaidIdAndTrashType(raidId, trashType);
    }

    /**
     * cursor 유무에 따라 알맞은 repository 메서드를 호출하여 {@code size + 1} 건을 fetch 한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param cursor    마지막 link ID. null 이면 첫 페이지
     * @param size      요청 페이지 크기 (hasNext 판정용 +1 추가됨)
     * @return 최대 (size + 1) 건의 link 목록
     */
    private List<TrashPhoto> fetchLinks(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size
    ) {
        final Pageable pageable = PageRequest.of(0, size + 1);
        if (cursor == null) {
            return this.trashPhotoRepository
                    .findByRaidIdAndTrashTypeOrderByIdDesc(raidId, trashType, pageable);
        }
        return this.trashPhotoRepository
                .findByRaidIdAndTrashTypeAndIdLessThanOrderByIdDesc(raidId, trashType, cursor, pageable);
    }
}
