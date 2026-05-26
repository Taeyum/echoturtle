package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

/**
 * {@link PhotoBinaryService} 단위 테스트.
 *
 * <p>디스크 read 호출 행위 및 파라미터 null 검증을 확인한다.
 * DB 메타 조회·권한 검증은 {@link PhotoMetaReader} 단위 테스트에서 별도 검증한다.</p>
 *
 * <p>2026-05 Phase 8-B-2: S3 GetObject 호출이 {@link ChatMediaStorageService#load(String)} 로
 * 대체된 후의 테스트.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class PhotoBinaryServiceTest {

    @Mock
    private PhotoMetaReader photoMetaReader;

    @Mock
    private ChatMediaStorageService chatMediaStorageService;

    @InjectMocks
    private PhotoBinaryService photoBinaryService;

    private UUID raidId;
    private UUID photoId;
    private UUID requesterId;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.photoId = UUID.randomUUID();
        this.requesterId = UUID.randomUUID();
    }

    // ─── fetchBinary — Happy Path ────────────────────────────────────────────────

    @Nested
    @DisplayName("fetchBinary — 디스크 스트림 조회")
    class FetchBinaryTest {

        @Test
        @DisplayName("[Happy] 유효한 메타가 있을 때 디스크 스트림을 반환한다")
        void validMeta_returnsPhotoStream() throws IOException {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("2026/05/22/key.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(chatMediaStorageService.load("2026/05/22/key.jpg")).willReturn(stubResource("hello".getBytes()));

            final PhotoBinaryService.PhotoBinary result =
                    photoBinaryService.fetchBinary(raidId, photoId, requesterId, null);

            assertThat(result).isNotNull();
            assertThat(result.contentType()).isEqualTo("image/jpeg");
            assertThat(result.etag()).contains(photoId.toString());
        }

        @Test
        @DisplayName("[Happy] 디스크 read 성공 시 ChatMediaStorageService.load 가 1회 호출된다")
        void fetchBinary_callsStorageOnce() throws IOException {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("2026/05/22/sample.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(chatMediaStorageService.load("2026/05/22/sample.jpg")).willReturn(stubResource("ok".getBytes()));

            photoBinaryService.fetchBinary(raidId, photoId, requesterId, null);

            then(chatMediaStorageService).should().load("2026/05/22/sample.jpg");
        }

        @Test
        @DisplayName("[Happy] requesterId가 null이어도 PUBLIC 사진이면 스트림을 반환한다")
        void nullRequester_publicPhoto_returnsStream() throws IOException {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("2026/05/22/pub.png", "image/png", photoId);
            given(photoMetaReader.read(raidId, photoId, null, null)).willReturn(meta);
            given(chatMediaStorageService.load("2026/05/22/pub.png")).willReturn(stubResource("p".getBytes()));

            final PhotoBinaryService.PhotoBinary result =
                    photoBinaryService.fetchBinary(raidId, photoId, null, null);

            assertThat(result.contentType()).isEqualTo("image/png");
        }
    }

    // ─── fetchBinary — Negative ──────────────────────────────────────────────────

    @Nested
    @DisplayName("fetchBinary — 파라미터 검증")
    class FetchBinaryValidationTest {

        @Test
        @DisplayName("[Negative] raidId가 null이면 NullPointerException이 발생한다")
        void nullRaidId_throwsNpe() {
            assertThatThrownBy(() -> photoBinaryService.fetchBinary(null, photoId, requesterId, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("[Negative] photoId가 null이면 NullPointerException이 발생한다")
        void nullPhotoId_throwsNpe() {
            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, null, requesterId, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("[Negative] PhotoMetaReader가 PHOTO_NOT_FOUND를 던지면 그대로 전파된다")
        void metaReaderThrows_propagatesException() {
            given(photoMetaReader.read(raidId, photoId, requesterId, null))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] PhotoMetaReader가 PHOTO_NOT_PARTICIPANT를 던지면 그대로 전파된다")
        void metaReaderThrowsNotParticipant_propagatesException() {
            given(photoMetaReader.read(raidId, photoId, requesterId, null))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT));

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_PARTICIPANT));
        }

        @Test
        @DisplayName("[Negative] 디스크에 파일이 없으면 PHOTO_NOT_FOUND 예외로 변환한다")
        void missingStorageObject_throwsPhotoNotFound() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("2026/05/22/missing.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(chatMediaStorageService.load("2026/05/22/missing.jpg"))
                    .willThrow(new ChatMediaNotFoundException("2026/05/22/missing.jpg"));

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] 디스크 read 중 IOException 은 PHOTO_STORAGE_UNAVAILABLE 예외로 변환한다")
        void storageIoFailure_throwsStorageUnavailable() throws IOException {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("2026/05/22/failure.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);

            final Resource brokenResource = new Resource() {
                @Override public java.io.InputStream getInputStream() throws IOException {
                    throw new IOException("simulated disk failure");
                }
                @Override public boolean exists() { return true; }
                @Override public boolean isReadable() { return false; }
                @Override public boolean isOpen() { return false; }
                @Override public boolean isFile() { return true; }
                @Override public java.net.URL getURL() { throw new UnsupportedOperationException(); }
                @Override public java.net.URI getURI() { throw new UnsupportedOperationException(); }
                @Override public java.io.File getFile() { throw new UnsupportedOperationException(); }
                @Override public long contentLength() { return 0; }
                @Override public long lastModified() { return 0; }
                @Override public Resource createRelative(final String relativePath) { throw new UnsupportedOperationException(); }
                @Override public String getFilename() { return "failure.jpg"; }
                @Override public String getDescription() { return "stub broken resource"; }
            };
            given(chatMediaStorageService.load("2026/05/22/failure.jpg")).willReturn(brokenResource);

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_STORAGE_UNAVAILABLE));
        }
    }

    // ─── 헬퍼 ────────────────────────────────────────────────────────────────────

    /** 임의 바이트로 채워진 in-memory Resource 를 반환한다 — load() stub 용. */
    private static Resource stubResource(final byte[] body) {
        return new Resource() {
            @Override public java.io.InputStream getInputStream() { return new ByteArrayInputStream(body); }
            @Override public boolean exists() { return true; }
            @Override public boolean isReadable() { return true; }
            @Override public boolean isOpen() { return false; }
            @Override public boolean isFile() { return true; }
            @Override public java.net.URL getURL() { throw new UnsupportedOperationException(); }
            @Override public java.net.URI getURI() { throw new UnsupportedOperationException(); }
            @Override public java.io.File getFile() { throw new UnsupportedOperationException(); }
            @Override public long contentLength() { return body.length; }
            @Override public long lastModified() { return 0; }
            @Override public Resource createRelative(final String relativePath) { throw new UnsupportedOperationException(); }
            @Override public String getFilename() { return "stub.bin"; }
            @Override public String getDescription() { return "in-memory stub"; }
        };
    }
}
