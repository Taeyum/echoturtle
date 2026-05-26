package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 binary 스트림 조회 서비스.
 *
 * <p>DB 메타 조회와 권한 검증은 {@link PhotoMetaReader} 에 위임하여 별도 Spring proxy 를 통해
 * 읽기 전용 트랜잭션이 실제로 적용되도록 보장한다. 트랜잭션이 커밋된 이후 디스크 IO 를 수행하여
 * 파일 read 가 DB 커넥션을 점유하지 않는다.</p>
 *
 * <p>2026-05 Phase 8-B-2: S3 GetObject relay 를 폐기하고 호스트 디스크
 * ({@code chat-media.storage.path}) 의 정적 파일을 직접 읽어 응답하는 패턴으로 전환됨.
 * 권한 검증 로직(uploader / raid 참여자 / ADMIN bypass) 은 변경되지 않았다.</p>
 *
 * @since 2026-04-26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoBinaryService {

    private final PhotoMetaReader photoMetaReader;
    private final ChatMediaStorageService chatMediaStorageService;

    /** 사진 binary 스트림과 메타정보를 담는 값 객체. */
    public record PhotoBinary(InputStream stream, String contentType, String etag) {}

    /** 저장소 접근에 필요한 최소 메타데이터. */
    public record PhotoMeta(String objectKey, String contentType, UUID photoId) {}

    /**
     * 사진 메타를 검증한 뒤 디스크에서 binary 스트림을 반환한다.
     *
     * <p>DB 조회·권한 검증은 {@link PhotoMetaReader#read}가 담당하며,
     * 트랜잭션 완료 후 디스크 IO 를 수행한다.
     * ADMIN/SUPER_ADMIN 역할의 요청자는 RAID_ONLY 접근 제한을 우회한다.</p>
     *
     * @param raidId        레이드 ID
     * @param photoId       사진 ID
     * @param requesterId   요청자 사용자 ID (비로그인이면 null)
     * @param requesterRole 요청자 역할 (비로그인이면 null)
     * @return 사진 binary 스트림
     * @throws BusinessException 사진이 없거나 접근 권한이 없는 경우
     * @since 2026-04-26
     */
    public PhotoBinary fetchBinary(
            final UUID raidId,
            final UUID photoId,
            final UUID requesterId,
            final String requesterRole
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");

        final PhotoMeta meta = this.photoMetaReader.read(raidId, photoId, requesterId, requesterRole);
        return this.streamFromStorage(meta);
    }

    private PhotoBinary streamFromStorage(final PhotoMeta meta) {
        try {
            final Resource resource = this.chatMediaStorageService.load(meta.objectKey());
            final InputStream inputStream = resource.getInputStream();
            final String etag = "\"%s\"".formatted(meta.photoId());

            log.debug("사진 binary 스트림 조회 - photoId={}, objectKey={}", meta.photoId(), meta.objectKey());
            return new PhotoBinary(inputStream, meta.contentType(), etag);
        } catch (final ChatMediaNotFoundException ex) {
            log.warn("사진 binary 파일 없음 - photoId={}, objectKey={}", meta.photoId(), meta.objectKey());
            throw new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND, ex);
        } catch (final IOException ex) {
            log.warn("사진 binary 디스크 read 실패 - photoId={}, objectKey={}, message={}",
                    meta.photoId(), meta.objectKey(), ex.getMessage());
            throw new BusinessException(ChatErrorCode.PHOTO_STORAGE_UNAVAILABLE, ex);
        }
    }
}
