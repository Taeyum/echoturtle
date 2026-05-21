package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.BinaryStream;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * PhotoBinaryService 단위 테스트.
 *
 * <p>Photo 메타 조회 → RAID_ONLY 권한 검증 → S3 스트림 위임 흐름을 검증한다.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PhotoBinaryService")
class PhotoBinaryServiceTest {

    @Mock
    PhotoService photoService;

    @Mock
    RaidPhotoPermissionPort permissionPort;

    @Mock
    PhotoStoragePort storagePort;

    @InjectMocks
    PhotoBinaryService service;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final UUID PHOTO_ID = UUID.randomUUID();
    private static final UUID REQUESTER_ID = UUID.randomUUID();
    private static final String OBJECT_KEY = "raids/r/photos/p.jpg";
    private static final String CONTENT_TYPE = "image/jpeg";
    private static final String ETAG = "\"abc123\"";

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("PUBLIC 사진은 비인증 요청도 binary 를 반환한다")
        void fetchBinary_publicAnonymous_returnsBinary() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.PUBLIC);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));
            given(storagePort.getBinary(OBJECT_KEY)).willReturn(newBinaryStream());

            final PhotoBinary binary = service.fetchBinary(RAID_ID, PHOTO_ID, null, null);

            assertThat(binary.contentType()).isEqualTo(CONTENT_TYPE);
            assertThat(binary.etag()).isEqualTo(ETAG);
            verify(permissionPort, never()).resolve(RAID_ID, null, null);
        }

        @Test
        @DisplayName("RAID_ONLY 사진은 참여자 권한일 때 binary 를 반환한다")
        void fetchBinary_raidOnlyParticipant_returnsBinary() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.RAID_ONLY);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));
            given(permissionPort.resolve(RAID_ID, REQUESTER_ID, "USER"))
                    .willReturn(new RaidPhotoPermission(RAID_ID, REQUESTER_ID, null, null, true, false));
            given(storagePort.getBinary(OBJECT_KEY)).willReturn(newBinaryStream());

            final PhotoBinary binary = service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "USER");

            assertThat(binary.etag()).isEqualTo(ETAG);
        }

        @Test
        @DisplayName("RAID_ONLY 사진은 admin 역할이면 binary 를 반환한다")
        void fetchBinary_raidOnlyAdmin_returnsBinary() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.RAID_ONLY);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));
            given(permissionPort.resolve(RAID_ID, REQUESTER_ID, "ADMIN"))
                    .willReturn(new RaidPhotoPermission(RAID_ID, REQUESTER_ID, null, null, false, true));
            given(storagePort.getBinary(OBJECT_KEY)).willReturn(newBinaryStream());

            final PhotoBinary binary = service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "ADMIN");

            assertThat(binary.contentType()).isEqualTo(CONTENT_TYPE);
        }
    }

    @Nested
    @DisplayName("Edge: 경계 / 멱등")
    class EdgeCase {

        @Test
        @DisplayName("RAID_ONLY 사진은 raid 주최자이면 binary 를 반환한다")
        void fetchBinary_raidOnlyHost_returnsBinary() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.RAID_ONLY);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));
            given(permissionPort.resolve(RAID_ID, REQUESTER_ID, "USER"))
                    .willReturn(new RaidPhotoPermission(RAID_ID, REQUESTER_ID, REQUESTER_ID, null, false, false));
            given(storagePort.getBinary(OBJECT_KEY)).willReturn(newBinaryStream());

            final PhotoBinary binary = service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "USER");

            assertThat(binary.etag()).isEqualTo(ETAG);
        }
    }

    @Nested
    @DisplayName("Negative: 실패 경로")
    class NegativeCase {

        @Test
        @DisplayName("Photo 미존재 시 PHOTO_NOT_FOUND 을 던진다")
        void fetchBinary_photoNotFound_throwsNotFound() {
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.empty());

            assertThatThrownBy(() -> service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "USER"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_NOT_FOUND));

            verify(storagePort, never()).getBinary(anyString());
        }

        @Test
        @DisplayName("Photo 가 unconfirmed 면 PHOTO_NOT_FOUND 을 던진다")
        void fetchBinary_photoUnconfirmed_throwsNotFound() {
            final Photo pending = Photo.createPending(
                    PHOTO_ID.toString(), RAID_ID, UUID.randomUUID(), OBJECT_KEY, PhotoVisibility.PUBLIC, CONTENT_TYPE);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(pending));

            assertThatThrownBy(() -> service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "USER"))
                    .isInstanceOf(BusinessException.class);

            verify(storagePort, never()).getBinary(anyString());
        }

        @Test
        @DisplayName("RAID_ONLY 사진을 비인증 요청자가 조회하면 PHOTO_NOT_PARTICIPANT 을 던진다")
        void fetchBinary_raidOnlyAnonymous_throwsForbidden() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.RAID_ONLY);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));

            assertThatThrownBy(() -> service.fetchBinary(RAID_ID, PHOTO_ID, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_NOT_PARTICIPANT));

            verify(storagePort, never()).getBinary(anyString());
        }

        @Test
        @DisplayName("RAID_ONLY 사진을 참여자가 아닌 사용자가 조회하면 PHOTO_NOT_PARTICIPANT 을 던진다")
        void fetchBinary_raidOnlyOutsider_throwsForbidden() {
            final Photo photo = createConfirmedPhoto(PhotoVisibility.RAID_ONLY);
            given(photoService.findByRaidIdAndId(RAID_ID, PHOTO_ID.toString())).willReturn(Optional.of(photo));
            given(permissionPort.resolve(RAID_ID, REQUESTER_ID, "USER"))
                    .willReturn(new RaidPhotoPermission(RAID_ID, REQUESTER_ID, null, null, false, false));

            assertThatThrownBy(() -> service.fetchBinary(RAID_ID, PHOTO_ID, REQUESTER_ID, "USER"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_NOT_PARTICIPANT));
        }

        @Test
        @DisplayName("raidId / photoId 가 null 이면 NPE 를 던진다")
        void fetchBinary_nullArgs_throwsNpe() {
            assertThatThrownBy(() -> service.fetchBinary(null, PHOTO_ID, REQUESTER_ID, "USER"))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> service.fetchBinary(RAID_ID, null, REQUESTER_ID, "USER"))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    private Photo createConfirmedPhoto(final PhotoVisibility visibility) {
        final Photo photo = Photo.builder()
                .id(PHOTO_ID.toString())
                .raidId(RAID_ID)
                .uploaderId(UUID.randomUUID())
                .objectKey(OBJECT_KEY)
                .visibility(visibility)
                .fileSize(1L)
                .contentType(CONTENT_TYPE)
                .uploadedAt(Instant.now())
                .confirmed(false)
                .build();
        photo.confirm();
        return photo;
    }

    private BinaryStream newBinaryStream() {
        final InputStream stream = new ByteArrayInputStream(new byte[]{0x01, 0x02, 0x03});
        return new BinaryStream(stream, CONTENT_TYPE, ETAG);
    }
}
