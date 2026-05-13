package kr.echoturtle.chatmedia.infrastructure.persistence;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 사진 MongoDB Repository.
 *
 * <p>hasNext 정확 판정을 위해 pageSize + 1 건을 fetch 하는 커서 페이지네이션을 사용한다.
 * UUIDv7 ID 기반 {@code _id &lt; cursor} 조건이 시간 역순과 일치한다.
 * Pageable 파라미터로 fetch size 를 동적으로 지정하여 Controller {@code size} 파라미터와 정합한다.</p>
 *
 * @since 2026-05-12
 */
public interface PhotoRepository extends MongoRepository<Photo, String> {

    /**
     * 지정된 레이드의 확정된 사진 목록을 ID 내림차순으로 조회한다.
     *
     * @param raidId    레이드 ID
     * @param confirmed 확정 여부 (true: 업로드 완료된 사진만)
     * @param pageable  페이지 설정 (size = pageSize + 1 로 hasNext 판정)
     * @return 사진 목록 (최대 pageable.getPageSize() 건)
     * @since 2026-05-12
     */
    @Query(value = "{ 'raidId': ?0, 'confirmed': ?1, '$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }",
            sort = "{ '_id': -1 }")
    List<Photo> findByRaidIdAndConfirmedOrderByIdDesc(UUID raidId, boolean confirmed, Pageable pageable);

    /**
     * 지정된 레이드의 특정 공개 범위 사진 목록을 ID 내림차순으로 조회한다.
     *
     * @param raidId     레이드 ID
     * @param confirmed  확정 여부
     * @param visibility 공개 범위
     * @param pageable   페이지 설정 (size = pageSize + 1 로 hasNext 판정)
     * @return 사진 목록 (최대 pageable.getPageSize() 건)
     * @since 2026-05-12
     */
    @Query(value = "{ 'raidId': ?0, 'confirmed': ?1, 'visibility': ?2, "
            + "'$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }",
            sort = "{ '_id': -1 }")
    List<Photo> findByRaidIdAndConfirmedAndVisibilityOrderByIdDesc(
            UUID raidId,
            boolean confirmed,
            PhotoVisibility visibility,
            Pageable pageable
    );

    /**
     * 지정된 레이드에서 커서(ID) 이전의 확정된 사진 목록을 ID 내림차순으로 조회한다.
     *
     * @param raidId    레이드 ID
     * @param confirmed 확정 여부 (true: 업로드 완료된 사진만)
     * @param cursor    마지막으로 수신한 사진의 ID (UUIDv7 문자열)
     * @param pageable  페이지 설정 (size = pageSize + 1 로 hasNext 판정)
     * @return 커서 이전 사진 목록 (최대 pageable.getPageSize() 건)
     * @since 2026-05-12
     */
    @Query(value = "{ 'raidId': ?0, 'confirmed': ?1, '_id': { '$lt': ?2 }, "
            + "'$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }",
            sort = "{ '_id': -1 }")
    List<Photo> findByRaidIdAndConfirmedAndIdLessThanOrderByIdDesc(
            UUID raidId,
            boolean confirmed,
            String cursor,
            Pageable pageable
    );

    /**
     * 지정된 레이드에서 커서(ID) 이전의 특정 공개 범위 사진 목록을 ID 내림차순으로 조회한다.
     *
     * @param raidId     레이드 ID
     * @param confirmed  확정 여부
     * @param visibility 공개 범위
     * @param cursor     마지막으로 수신한 사진의 ID (UUIDv7 문자열)
     * @param pageable   페이지 설정 (size = pageSize + 1 로 hasNext 판정)
     * @return 커서 이전 사진 목록 (최대 pageable.getPageSize() 건)
     * @since 2026-05-12
     */
    @Query(value = "{ 'raidId': ?0, 'confirmed': ?1, 'visibility': ?2, '_id': { '$lt': ?3 }, "
            + "'$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }",
            sort = "{ '_id': -1 }")
    List<Photo> findByRaidIdAndConfirmedAndVisibilityAndIdLessThanOrderByIdDesc(
            UUID raidId,
            boolean confirmed,
            PhotoVisibility visibility,
            String cursor,
            Pageable pageable
    );

    /**
     * 레이드 ID, 업로더 ID, 객체 키로 단건 조회한다 (confirm 소유권 검증용).
     *
     * @param raidId     레이드 ID
     * @param uploaderId 업로더 사용자 ID
     * @param objectKey  S3 객체 키
     * @return 사진 Optional
     * @since 2026-05-12
     */
    @Query("{ 'raidId': ?0, 'uploaderId': ?1, 'objectKey': ?2, "
            + "'$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }")
    Optional<Photo> findByRaidIdAndUploaderIdAndObjectKey(UUID raidId, UUID uploaderId, String objectKey);

    /**
     * 레이드 ID와 사진 ID로 단건 조회한다.
     *
     * @param raidId 레이드 ID
     * @param id     사진 ID
     * @return 사진 Optional
     * @since 2026-05-12
     */
    Optional<Photo> findByRaidIdAndId(UUID raidId, String id);

    /**
     * 레이드 ID와 사진 ID로 활성 사진만 조회한다.
     *
     * @param raidId 레이드 ID
     * @param id     사진 ID
     * @return 활성 사진 Optional
     * @since 2026-05-13
     */
    @Query("{ 'raidId': ?0, '_id': ?1, '$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }")
    Optional<Photo> findActiveByRaidIdAndId(UUID raidId, String id);

    /**
     * 지정된 레이드에 특정 가시성의 확정된 사진이 존재하는지 확인한다.
     *
     * <p>RAID_ONLY 사진 존재 여부를 페이지 단위가 아닌 레이드 전체 범위에서 사전 검증하는 데 사용한다.</p>
     *
     * @param raidId     레이드 ID
     * @param confirmed  확정 여부
     * @param visibility 공개 범위
     * @return 해당 조건을 만족하는 사진이 존재하면 true
     * @since 2026-05-12
     */
    @Query(value = "{ 'raidId': ?0, 'confirmed': ?1, 'visibility': ?2, "
            + "'$or': [ { 'deleteStatus': null }, { 'deleteStatus': 'ACTIVE' } ] }",
            exists = true)
    boolean existsByRaidIdAndConfirmedAndVisibility(UUID raidId, boolean confirmed, PhotoVisibility visibility);
}
