package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

/**
 * {@link PhotoBinaryService} 단위 테스트.
 *
 * <p>S3 스트림 호출 행위 및 파라미터 null 검증을 확인한다.
 * DB 메타 조회·권한 검증은 {@link PhotoMetaReader} 단위 테스트에서 별도 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class PhotoBinaryServiceTest {

    @Mock
    private PhotoMetaReader photoMetaReader;

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Properties s3Properties;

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
    @DisplayName("fetchBinary — S3 스트림 조회")
    class FetchBinaryTest {

        @Test
        @DisplayName("[Happy] 유효한 메타가 있을 때 S3 스트림을 반환한다")
        void validMeta_returnsPhotoStream() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("photos/key.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(s3Properties.bucket()).willReturn("test-bucket");
            given(s3Client.getObject(any(GetObjectRequest.class))).willReturn(mockS3Stream());

            final PhotoBinaryService.PhotoBinary result =
                    photoBinaryService.fetchBinary(raidId, photoId, requesterId, null);

            assertThat(result).isNotNull();
            assertThat(result.contentType()).isEqualTo("image/jpeg");
            assertThat(result.etag()).contains(photoId.toString());
        }

        @Test
        @DisplayName("[Happy] S3 스트림 조회 성공 시 S3Client.getObject가 1회 호출된다")
        void fetchBinary_callsS3ClientOnce() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("photos/sample.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(s3Properties.bucket()).willReturn("echoturtle-bucket");
            given(s3Client.getObject(any(GetObjectRequest.class))).willReturn(mockS3Stream());

            photoBinaryService.fetchBinary(raidId, photoId, requesterId, null);

            then(s3Client).should().getObject(any(GetObjectRequest.class));
        }

        @Test
        @DisplayName("[Happy] requesterId가 null이어도 PUBLIC 사진이면 스트림을 반환한다")
        void nullRequester_publicPhoto_returnsStream() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("photos/pub.jpg", "image/png", photoId);
            given(photoMetaReader.read(raidId, photoId, null, null)).willReturn(meta);
            given(s3Properties.bucket()).willReturn("test-bucket");
            given(s3Client.getObject(any(GetObjectRequest.class))).willReturn(mockS3Stream());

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
        @DisplayName("[Negative] S3 객체가 없으면 PHOTO_NOT_FOUND 예외로 변환한다")
        void missingStorageObject_throwsPhotoNotFound() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("photos/missing.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(s3Properties.bucket()).willReturn("test-bucket");
            given(s3Client.getObject(any(GetObjectRequest.class)))
                    .willThrow(NoSuchKeyException.builder().build());

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] S3 조회 장애는 PHOTO_STORAGE_UNAVAILABLE 예외로 변환한다")
        void storageFailure_throwsStorageUnavailable() {
            final PhotoBinaryService.PhotoMeta meta =
                    new PhotoBinaryService.PhotoMeta("photos/failure.jpg", "image/jpeg", photoId);
            given(photoMetaReader.read(raidId, photoId, requesterId, null)).willReturn(meta);
            given(s3Properties.bucket()).willReturn("test-bucket");
            given(s3Client.getObject(any(GetObjectRequest.class)))
                    .willThrow(SdkClientException.create("storage unavailable"));

            assertThatThrownBy(() -> photoBinaryService.fetchBinary(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_STORAGE_UNAVAILABLE));
        }
    }

    // ─── 헬퍼 ────────────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private ResponseInputStream<GetObjectResponse> mockS3Stream() {
        return mock(ResponseInputStream.class);
    }
}
