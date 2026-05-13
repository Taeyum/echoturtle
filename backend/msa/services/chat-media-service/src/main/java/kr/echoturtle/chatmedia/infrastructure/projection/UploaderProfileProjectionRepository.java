package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 업로더 프로필 projection repository.
 *
 * @since 2026-05-13
 */
public interface UploaderProfileProjectionRepository extends MongoRepository<UploaderProfileProjection, String> {

    /**
     * 사용자 ID 목록으로 프로필 projection 을 조회한다.
     *
     * @param userIds 사용자 ID 목록
     * @return 프로필 projection 목록
     * @since 2026-05-13
     */
    List<UploaderProfileProjection> findAllByUserIdIn(Collection<UUID> userIds);
}
