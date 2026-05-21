package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.TrashPhoto;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort.RecordTrashPhotoPage;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link RecordPhotoQueryAdapter} 단위 테스트.
 *
 * @since 2026-05-09
 */
@ExtendWith(MockitoExtension.class)
class RecordPhotoQueryAdapterTest {

    private static final UUID RAID_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final TrashReportType TYPE = TrashReportType.CIGARETTE;

    @Mock
    private TrashPhotoRepository trashPhotoRepository;

    @Mock
    private PhotoRepository photoRepository;

    @InjectMocks
    private RecordPhotoQueryAdapter adapter;

    @Test
    @DisplayName("cursor null 이면 첫 페이지 fetch 메서드를 호출하고 size 초과분으로 hasNext 를 판정한다")
    void cursor_null_첫_페이지_fetch_와_hasNext_판정() {
        // given — 21 개 link 반환 (size+1) + 21 개 photo
        final List<TrashPhoto> links = createLinks(21);
        final List<Photo> photos = createPhotos(links);
        given(trashPhotoRepository.findByRaidIdAndTrashTypeOrderByIdDesc(
                org.mockito.ArgumentMatchers.eq(RAID_ID),
                org.mockito.ArgumentMatchers.eq(TYPE),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(links);
        given(photoRepository.findAllById(org.mockito.ArgumentMatchers.<Iterable<String>>any()))
                .willReturn(photos);

        // when
        final RecordTrashPhotoPage page = adapter.query(RAID_ID, TYPE, null, 20);

        // then
        assertThat(page.hasNext()).isTrue();
        assertThat(page.photos()).hasSize(20);
        assertThat(page.nextCursor()).isEqualTo(links.get(19).getId());
    }

    @Test
    @DisplayName("cursor 가 지정되면 IdLessThan 메서드를 호출한다")
    void cursor_지정_시_IdLessThan_메서드_호출() {
        // given
        final String cursor = "cursor-id-100";
        given(trashPhotoRepository.findByRaidIdAndTrashTypeAndIdLessThanOrderByIdDesc(
                org.mockito.ArgumentMatchers.eq(RAID_ID),
                org.mockito.ArgumentMatchers.eq(TYPE),
                org.mockito.ArgumentMatchers.eq(cursor),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(List.of());

        // when
        adapter.query(RAID_ID, TYPE, cursor, 20);

        // then
        verify(trashPhotoRepository, times(1))
                .findByRaidIdAndTrashTypeAndIdLessThanOrderByIdDesc(
                        org.mockito.ArgumentMatchers.eq(RAID_ID),
                        org.mockito.ArgumentMatchers.eq(TYPE),
                        org.mockito.ArgumentMatchers.eq(cursor),
                        org.mockito.ArgumentMatchers.any(Pageable.class));
    }

    @Test
    @DisplayName("repository 가 빈 결과면 photos=[], hasNext=false, nextCursor=null 을 반환한다")
    void repository_빈_결과_시_빈_응답_반환() {
        given(trashPhotoRepository.findByRaidIdAndTrashTypeOrderByIdDesc(
                org.mockito.ArgumentMatchers.eq(RAID_ID),
                org.mockito.ArgumentMatchers.eq(TYPE),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(List.of());

        final RecordTrashPhotoPage page = adapter.query(RAID_ID, TYPE, null, 20);

        assertThat(page.photos()).isEmpty();
        assertThat(page.hasNext()).isFalse();
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    @DisplayName("repository 결과가 size 와 같거나 적으면 hasNext=false 이다")
    void repository_결과가_size_이하면_hasNext_false() {
        final List<TrashPhoto> links = createLinks(5);
        final List<Photo> photos = createPhotos(links);
        given(trashPhotoRepository.findByRaidIdAndTrashTypeOrderByIdDesc(
                org.mockito.ArgumentMatchers.eq(RAID_ID),
                org.mockito.ArgumentMatchers.eq(TYPE),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(links);
        given(photoRepository.findAllById(org.mockito.ArgumentMatchers.<Iterable<String>>any()))
                .willReturn(photos);

        final RecordTrashPhotoPage page = adapter.query(RAID_ID, TYPE, null, 20);

        assertThat(page.hasNext()).isFalse();
        assertThat(page.photos()).hasSize(5);
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    @DisplayName("photo metadata 가 누락된 link 는 응답에서 제외된다")
    void photo_metadata_누락_link_는_제외된다() {
        // given — 3 link 중 1번째 photo metadata 만 보유
        final List<TrashPhoto> links = createLinks(3);
        final List<Photo> photos = List.of(createPhoto(links.get(0).getPhotoId()));
        given(trashPhotoRepository.findByRaidIdAndTrashTypeOrderByIdDesc(
                org.mockito.ArgumentMatchers.eq(RAID_ID),
                org.mockito.ArgumentMatchers.eq(TYPE),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .willReturn(links);
        given(photoRepository.findAllById(org.mockito.ArgumentMatchers.<Iterable<String>>any()))
                .willReturn(photos);

        // when
        final RecordTrashPhotoPage page = adapter.query(RAID_ID, TYPE, null, 20);

        // then — photo 가 있는 1건만 응답에 포함
        assertThat(page.photos()).hasSize(1);
        assertThat(page.photos().get(0).photoId()).isEqualTo(links.get(0).getPhotoId());
    }

    @Test
    @DisplayName("count 호출은 repository 의 countByRaidIdAndTrashType 에 위임된다")
    void count_위임() {
        given(trashPhotoRepository.countByRaidIdAndTrashType(RAID_ID, TYPE)).willReturn(42L);

        final long result = adapter.count(RAID_ID, TYPE);

        assertThat(result).isEqualTo(42L);
        verify(trashPhotoRepository, times(1)).countByRaidIdAndTrashType(RAID_ID, TYPE);
    }

    private static List<TrashPhoto> createLinks(final int size) {
        return java.util.stream.IntStream.range(0, size)
                .mapToObj(i -> TrashPhoto.builder()
                        .id(String.format("019e0%04d-0000-7000-8000-000000000000", size - i))
                        .raidId(RAID_ID)
                        .photoId("photo-" + i)
                        .trashType(TYPE)
                        .linkedAt(Instant.parse("2026-05-01T10:00:00Z"))
                        .build())
                .toList();
    }

    private static List<Photo> createPhotos(final List<TrashPhoto> links) {
        return links.stream()
                .map(link -> createPhoto(link.getPhotoId()))
                .toList();
    }

    private static Photo createPhoto(final String photoId) {
        return Photo.builder()
                .id(photoId)
                .raidId(RAID_ID)
                .uploaderId(UUID.randomUUID())
                .objectKey("photos/" + photoId + ".jpg")
                .visibility(PhotoVisibility.PUBLIC)
                .fileSize(1024L)
                .contentType("image/jpeg")
                .uploadedAt(Instant.parse("2026-05-01T10:00:00Z"))
                .confirmed(true)
                .build();
    }
}
