package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link PhotoDeleteService} 단위 테스트.
 *
 * <p>권한 매트릭스: uploader / raid host / ADMIN / SUPER_ADMIN / outsider × {@code S3 success/fail}.
 * Happy:Edge:Negative = 40:30:30 비율을 따른다.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PhotoDeleteServiceTest {

    private static final String BUCKET = "echoturtle-test";
    private static final String OBJECT_KEY = "photos/2026/05/test.jpg";

    @Mock
    private PhotoRepository photoRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Properties s3Properties;

    @InjectMocks
    private PhotoDeleteService service;

    private UUID raidId;
    private UUID photoId;
    private UUID uploaderId;
    private UUID hostId;
    private UUID outsiderId;
    private Photo photo;
    private Raid raid;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.photoId = UUID.randomUUID();
        this.uploaderId = UUID.randomUUID();
        this.hostId = UUID.randomUUID();
        this.outsiderId = UUID.randomUUID();

        this.photo = org.mockito.Mockito.mock(Photo.class);
        given(this.photo.getUploaderId()).willReturn(this.uploaderId);
        given(this.photo.getObjectKey()).willReturn(OBJECT_KEY);

        this.raid = org.mockito.Mockito.mock(Raid.class);
        given(this.raid.getCreatorId()).willReturn(this.hostId);

        given(this.s3Properties.bucket()).willReturn(BUCKET);
    }

    // ========== Happy (4) ==========

    @Nested
    @DisplayName("Happy — 삭제 권한이 있는 경우")
    class Happy {

        @Test
        @DisplayName("업로더 본인은 자신의 사진을 삭제할 수 있다")
        void uploader_can_delete_own_photo() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when
            service.delete(raidId, photoId, uploaderId, "USER");

            // then
            verify(s3Client, times(1)).deleteObject(any(Consumer.class));
            verify(photoRepository, times(1)).delete(photo);
        }

        @Test
        @DisplayName("레이드 주최자는 사진을 삭제할 수 있다")
        void host_can_delete_photo() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when
            service.delete(raidId, photoId, hostId, "USER");

            // then
            verify(photoRepository, times(1)).delete(photo);
        }

        @Test
        @DisplayName("ADMIN 권한자는 모든 사진을 삭제할 수 있다")
        void admin_can_delete_any_photo() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when
            service.delete(raidId, photoId, outsiderId, "ADMIN");

            // then
            verify(photoRepository, times(1)).delete(photo);
        }

        @Test
        @DisplayName("SUPER_ADMIN 권한자는 모든 사진을 삭제할 수 있다")
        void super_admin_can_delete_any_photo() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when
            service.delete(raidId, photoId, outsiderId, "SUPER_ADMIN");

            // then
            verify(photoRepository, times(1)).delete(photo);
        }
    }

    // ========== Edge (3) ==========

    @Nested
    @DisplayName("Edge — 경계 조건")
    class Edge {

        @Test
        @DisplayName("S3 deleteObject가 실패해도 메타데이터 삭제는 계속 진행한다 (orphan object 허용)")
        void s3_failure_does_not_block_metadata_delete() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));
            willThrow(S3Exception.builder().message("simulated s3 failure").statusCode(500).build())
                    .given(s3Client).deleteObject(any(Consumer.class));

            // when & then — 예외 없이 정상 종료, metadata delete 호출됨
            service.delete(raidId, photoId, uploaderId, "USER");

            verify(photoRepository, times(1)).delete(photo);
        }

        @Test
        @DisplayName("requesterRole이 null이어도 업로더 본인이면 삭제할 수 있다")
        void null_role_allows_uploader() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when
            service.delete(raidId, photoId, uploaderId, null);

            // then
            verify(photoRepository, times(1)).delete(photo);
        }

        @Test
        @DisplayName("raidId 또는 photoId 또는 requesterId가 null이면 NullPointerException을 던진다")
        void null_required_params_throw_npe() {
            // when & then
            assertThatThrownBy(() -> service.delete(null, photoId, uploaderId, "USER"))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("raidId");

            assertThatThrownBy(() -> service.delete(raidId, null, uploaderId, "USER"))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("photoId");

            assertThatThrownBy(() -> service.delete(raidId, photoId, null, "USER"))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("requesterId");

            verify(photoRepository, never()).delete(any());
        }
    }

    // ========== Negative (3) ==========

    @Nested
    @DisplayName("Negative — 삭제 실패 케이스")
    class Negative {

        @Test
        @DisplayName("외부인이 삭제를 시도하면 CHAT_016 PHOTO_DELETE_FORBIDDEN을 던진다")
        void outsider_cannot_delete() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.of(raid));

            // when & then
            assertThatThrownBy(() -> service.delete(raidId, photoId, outsiderId, "USER"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_DELETE_FORBIDDEN);

            verify(photoRepository, never()).delete(any());
            verify(s3Client, never()).deleteObject(any(Consumer.class));
        }

        @Test
        @DisplayName("존재하지 않는 사진을 삭제 시도하면 CHAT_012 PHOTO_NOT_FOUND를 던진다")
        void missing_photo_returns_not_found() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> service.delete(raidId, photoId, uploaderId, "USER"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.PHOTO_NOT_FOUND);

            verify(raidRepository, never()).findById(any());
            verify(photoRepository, never()).delete(any());
        }

        @Test
        @DisplayName("존재하지 않는 레이드의 사진 삭제 시도는 CHAT_001 CHAT_RAID_NOT_FOUND를 던진다")
        void missing_raid_returns_not_found() {
            // given
            given(photoRepository.findByRaidIdAndId(raidId, photoId.toString()))
                    .willReturn(Optional.of(photo));
            given(raidRepository.findById(raidId))
                    .willReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> service.delete(raidId, photoId, uploaderId, "USER"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ChatErrorCode.CHAT_RAID_NOT_FOUND);

            verify(photoRepository, never()).delete(any());
        }
    }
}
