package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * 레이드 사진 권한 projection repository.
 *
 * @since 2026-05-13
 */
public interface RaidPhotoPermissionProjectionRepository extends MongoRepository<RaidPhotoPermissionProjection, String> {

    /**
     * 레이드와 사용자 기준 권한 projection 을 조회한다.
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 권한 projection
     * @since 2026-05-13
     */
    Optional<RaidPhotoPermissionProjection> findByRaidIdAndUserId(UUID raidId, UUID userId);
}
