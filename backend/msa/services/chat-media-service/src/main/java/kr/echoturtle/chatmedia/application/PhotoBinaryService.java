package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.BinaryStream;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 binary 스트림 조회 서비스.
 *
 * <p>MongoDB Photo 메타 검증 + RAID_ONLY 권한 확인 후 S3 객체 binary 스트림을 반환한다.
 * RAID_ONLY 가시성 사진은 비인증 사용자에게 노출되지 않으며, 인증 사용자도 raid 참여자/주최자/관리자가
 * 아니면 차단된다. 권한 확인은 {@link RaidPhotoPermissionPort} 의 projection 우선 + engagement HTTP
 * fallback 구조를 그대로 활용한다.</p>
 *
 * <p>Photo 메타 조회와 S3 스트림 시작 사이에 트랜잭션은 필요하지 않다 (MongoDB 단일 read,
 * 외부 S3 호출은 트랜잭션 밖에서 수행되어야 함).</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoBinaryService {

    private final PhotoService photoService;
    private final RaidPhotoPermissionPort permissionPort;
    private final PhotoStoragePort storagePort;

    /**
     * 사진 메타·권한을 검증한 뒤 S3 에서 binary 스트림을 반환한다.
     *
     * <p>RAID_ONLY 사진은 비인증 요청을 차단한다.
     * 인증 요청은 {@link RaidPhotoPermissionPort#resolve} 결과의 {@link RaidPhotoPermission#canReadRaidOnly()}
     * 가 true 일 때만 허용된다 (참여자·주최자·관리자).</p>
     *
     * @param raidId        레이드 ID
     * @param photoId       사진 ID
     * @param requesterId   요청자 사용자 ID (비인증이면 null)
     * @param requesterRole 요청자 역할 (비인증이면 null)
     * @return binary 스트림 + contentType + etag
     * @throws BusinessException 사진 부재 / 미확정 / 삭제된 사진 ({@link ChatMediaErrorCode#PHOTO_NOT_FOUND}),
     *                           RAID_ONLY 권한 부족 ({@link ChatMediaErrorCode#PHOTO_NOT_PARTICIPANT})
     * @since 2026-05-18
     */
    public PhotoBinary fetchBinary(
            final UUID raidId,
            final UUID photoId,
            final UUID requesterId,
            final String requesterRole
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");

        final Photo photo = this.photoService.findByRaidIdAndId(raidId, photoId.toString())
                .filter(Photo::isActive)
                .filter(Photo::isConfirmed)
                .orElseThrow(() -> new BusinessException(ChatMediaErrorCode.PHOTO_NOT_FOUND));

        if (photo.isRaidOnly()) {
            requireRaidOnlyAccess(raidId, requesterId, requesterRole);
        }

        final BinaryStream stream = this.storagePort.getBinary(photo.getObjectKey());
        log.debug("사진 binary 응답 준비 — raidId={}, photoId={}", raidId, photoId);
        return new PhotoBinary(stream.stream(), stream.contentType(), stream.etag());
    }

    private void requireRaidOnlyAccess(
            final UUID raidId,
            final UUID requesterId,
            final String requesterRole
    ) {
        if (requesterId == null) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_NOT_PARTICIPANT);
        }
        final RaidPhotoPermission permission = this.permissionPort.resolve(raidId, requesterId, requesterRole);
        if (!permission.canReadRaidOnly()) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_NOT_PARTICIPANT);
        }
    }

    /**
     * 사진 binary 응답 값 객체.
     *
     * @param stream      S3 응답 InputStream (호출자가 close 책임)
     * @param contentType MIME 타입
     * @param etag        S3 가 발급한 ETag
     * @since 2026-05-18
     */
    public record PhotoBinary(InputStream stream, String contentType, String etag) {
    }
}
