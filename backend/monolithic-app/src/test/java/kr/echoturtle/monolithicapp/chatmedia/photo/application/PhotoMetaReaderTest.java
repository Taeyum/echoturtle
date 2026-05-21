package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * {@link PhotoMetaReader} 단위 테스트.
 *
 * <p>클래스 레벨 {@code @Transactional(readOnly = true)} 어노테이션 존재,
 * 메타 조회 정상 경로, 권한 검증 실패 경로를 확인한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class PhotoMetaReaderTest {

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @InjectMocks
    private PhotoMetaReader photoMetaReader;

    private UUID raidId;
    private UUID photoId;
    private UUID requesterId;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.photoId = UUID.randomUUID();
        this.requesterId = UUID.randomUUID();
    }

    // ─── @Transactional(readOnly=true) 클래스 레벨 선언 검증 ──────────────────────

    @Nested
    @DisplayName("@Transactional(readOnly=true) 클래스 선언 검증")
    class TransactionalDeclarationTest {

        @Test
        @DisplayName("[Happy] PhotoMetaReader 클래스에 @Transactional(readOnly=true)가 선언되어야 한다")
        void classLevel_hasReadOnlyTransactional() {
            final Transactional annotation = PhotoMetaReader.class.getAnnotation(Transactional.class);

            assertThat(annotation)
                    .as("PhotoMetaReader 클래스 레벨에 @Transactional이 선언되어야 한다")
                    .isNotNull();
            assertThat(annotation.readOnly())
                    .as("readOnly=true이어야 한다")
                    .isTrue();
        }

        @Test
        @DisplayName("[Happy] PhotoBinaryService 클래스에는 @Transactional이 없어야 한다")
        void photoBinaryService_noClassLevelTransactional() {
            final Transactional annotation = PhotoBinaryService.class.getAnnotation(Transactional.class);

            assertThat(annotation)
                    .as("PhotoBinaryService 클래스 레벨에 @Transactional이 없어야 한다 — S3 IO는 트랜잭션 밖에서 실행")
                    .isNull();
        }
    }

    // ─── read — Happy Path ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("read — 메타 조회 및 권한 검증")
    class ReadTest {

        @Test
        @DisplayName("[Happy] PUBLIC 사진 — 비로그인 요청자도 메타 조회에 성공한다")
        void publicPhoto_anonymousRequester_returnsMeta() {
            final Photo photo = publicPhotoWith("photos/key.jpg", "image/jpeg");
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            final PhotoBinaryService.PhotoMeta meta = photoMetaReader.read(raidId, photoId, null, null);

            assertThat(meta.contentType()).isEqualTo("image/jpeg");
            assertThat(meta.objectKey()).isEqualTo("photos/key.jpg");
            assertThat(meta.photoId()).isEqualTo(photoId);
        }

        @Test
        @DisplayName("[Happy] RAID_ONLY 사진 — 레이드 호스트는 메타 조회에 성공한다")
        void raidOnlyPhoto_raidHost_returnsMeta() {
            final Photo photo = raidOnlyPhotoWith("photos/key.jpg", "image/png");
            final Raid raid = Raid.builder().id(raidId).creatorId(requesterId).build();

            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));

            final PhotoBinaryService.PhotoMeta meta = photoMetaReader.read(raidId, photoId, requesterId, null);

            assertThat(meta.contentType()).isEqualTo("image/png");
        }

        @Test
        @DisplayName("[Happy] RAID_ONLY 사진 — 레이드 참여자는 메타 조회에 성공한다")
        void raidOnlyPhoto_participant_returnsMeta() {
            final Photo photo = raidOnlyPhotoWith("photos/key.jpg", "image/jpeg");
            final Raid raid = Raid.builder().id(raidId).creatorId(UUID.randomUUID()).build();

            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(raidId, requesterId)).willReturn(true);

            final PhotoBinaryService.PhotoMeta meta = photoMetaReader.read(raidId, photoId, requesterId, null);

            assertThat(meta.photoId()).isEqualTo(photoId);
        }

        @Test
        @DisplayName("[Edge] contentType이 blank인 사진 — 기본 application/octet-stream으로 대체한다")
        void blankContentType_usesDefaultContentType() {
            final Photo photo = Photo.builder()
                    .id(photoId.toString())
                    .raidId(raidId)
                    .objectKey("photos/key.bin")
                    .visibility(PhotoVisibility.PUBLIC)
                    .contentType("   ")
                    .confirmed(true)
                    .build();
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            final PhotoBinaryService.PhotoMeta meta = photoMetaReader.read(raidId, photoId, null, null);

            assertThat(meta.contentType()).isEqualTo("application/octet-stream");
        }

        @Test
        @DisplayName("[Edge] contentType이 null인 사진 — 기본 application/octet-stream으로 대체한다")
        void nullContentType_usesDefaultContentType() {
            final Photo photo = Photo.builder()
                    .id(photoId.toString())
                    .raidId(raidId)
                    .objectKey("photos/key.bin")
                    .visibility(PhotoVisibility.PUBLIC)
                    .contentType(null)
                    .confirmed(true)
                    .build();
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            final PhotoBinaryService.PhotoMeta meta = photoMetaReader.read(raidId, photoId, null, null);

            assertThat(meta.contentType()).isEqualTo("application/octet-stream");
        }
    }

    // ─── read — Negative ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("read — 예외 케이스")
    class ReadExceptionTest {

        @Test
        @DisplayName("[Negative] 존재하지 않는 photoId — PHOTO_NOT_FOUND 예외가 발생한다")
        void unknownPhotoId_throwsPhotoNotFound() {
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.empty());

            assertThatThrownBy(() -> photoMetaReader.read(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] confirmed=false 사진 — PHOTO_NOT_FOUND 예외가 발생한다")
        void unconfirmedPhoto_throwsPhotoNotFound() {
            final Photo photo = Photo.builder()
                    .id(photoId.toString())
                    .raidId(raidId)
                    .objectKey("photos/key.jpg")
                    .visibility(PhotoVisibility.PUBLIC)
                    .contentType("image/jpeg")
                    .confirmed(false)
                    .build();
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            assertThatThrownBy(() -> photoMetaReader.read(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] raidId가 다른 사진 — PHOTO_NOT_FOUND 예외가 발생한다")
        void photoFromOtherRaid_throwsPhotoNotFound() {
            final Photo photo = Photo.builder()
                    .id(photoId.toString())
                    .raidId(UUID.randomUUID()) // 다른 raidId
                    .objectKey("photos/key.jpg")
                    .visibility(PhotoVisibility.PUBLIC)
                    .contentType("image/jpeg")
                    .confirmed(true)
                    .build();
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            assertThatThrownBy(() -> photoMetaReader.read(raidId, photoId, requesterId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("[Negative] RAID_ONLY 사진에 비참여자가 요청 — PHOTO_NOT_PARTICIPANT 예외가 발생한다")
        void raidOnlyPhoto_nonParticipant_throwsNotParticipant() {
            final UUID nonParticipantId = UUID.randomUUID();
            final Photo photo = raidOnlyPhotoWith("photos/key.jpg", "image/jpeg");
            final Raid raid = Raid.builder().id(raidId).creatorId(UUID.randomUUID()).build();

            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(raidId, nonParticipantId)).willReturn(false);

            assertThatThrownBy(() -> photoMetaReader.read(raidId, photoId, nonParticipantId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_PARTICIPANT));
        }

        @Test
        @DisplayName("[Negative] RAID_ONLY 사진에 requesterId null — PHOTO_NOT_PARTICIPANT 예외가 발생한다")
        void raidOnlyPhoto_nullRequesterId_throwsNotParticipant() {
            final Photo photo = raidOnlyPhotoWith("photos/key.jpg", "image/jpeg");
            given(photoRepository.findById(photoId.toString())).willReturn(Optional.of(photo));

            assertThatThrownBy(() -> photoMetaReader.read(raidId, photoId, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatErrorCode.PHOTO_NOT_PARTICIPANT));
        }
    }

    // ─── 헬퍼 ────────────────────────────────────────────────────────────────────

    private Photo publicPhotoWith(final String objectKey, final String contentType) {
        return Photo.builder()
                .id(this.photoId.toString())
                .raidId(this.raidId)
                .objectKey(objectKey)
                .visibility(PhotoVisibility.PUBLIC)
                .contentType(contentType)
                .confirmed(true)
                .build();
    }

    private Photo raidOnlyPhotoWith(final String objectKey, final String contentType) {
        return Photo.builder()
                .id(this.photoId.toString())
                .raidId(this.raidId)
                .objectKey(objectKey)
                .visibility(PhotoVisibility.RAID_ONLY)
                .contentType(contentType)
                .confirmed(true)
                .build();
    }
}
