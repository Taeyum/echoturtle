package kr.echoturtle.chatmedia.infrastructure.persistence;

import kr.echoturtle.chatmedia.domain.TrashPhoto;
import kr.echoturtle.chatmedia.domain.TrashType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 종류별 사진 link MongoDB Repository.
 *
 * <p>cursor pagination 은 size+1 페이지를 fetch 하여 hasNext 를 판정한다.
 * 동적 limit 은 {@link Pageable} 의 pageSize 로 지정하며 정렬은 메서드명이 강제한다 —
 * UUIDv7 {@code _id} desc 가 시간 역순과 일치.</p>
 *
 * @since 2026-05-12
 */
public interface TrashPhotoRepository extends MongoRepository<TrashPhoto, String> {

    /**
     * 지정된 레이드·종류의 최신 link 를 ID 내림차순으로 조회한다.
     *
     * <p>첫 페이지 조회용. {@link Pageable#getPageSize()} 만큼 반환한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param pageable  page 0, pageSize=size+1 (hasNext 판정용)
     * @return link 목록 (최대 pageSize)
     * @since 2026-05-12
     */
    List<TrashPhoto> findByRaidIdAndTrashTypeOrderByIdDesc(
            UUID raidId, TrashType trashType, Pageable pageable);

    /**
     * 지정된 레이드·종류에서 cursor(ID) 미만의 link 를 ID 내림차순으로 조회한다.
     *
     * <p>후속 페이지 조회용. {@link Pageable#getPageSize()} 만큼 반환한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param cursor    마지막으로 수신한 link 의 ID (UUIDv7 문자열)
     * @param pageable  page 0, pageSize=size+1
     * @return cursor 미만 link 목록 (최대 pageSize)
     * @since 2026-05-12
     */
    List<TrashPhoto> findByRaidIdAndTrashTypeAndIdLessThanOrderByIdDesc(
            UUID raidId, TrashType trashType, String cursor, Pageable pageable);

    /**
     * 지정된 레이드·종류의 link 총 개수를 반환한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @return link 총 개수
     * @since 2026-05-12
     */
    long countByRaidIdAndTrashType(UUID raidId, TrashType trashType);

    /**
     * 레이드 ID와 사진 ID로 link 를 단건 조회한다 (멱등 중복 확인용).
     *
     * @param raidId  레이드 ID
     * @param photoId chat Photo._id (UUIDv7 String)
     * @return TrashPhoto link Optional
     * @since 2026-05-12
     */
    Optional<TrashPhoto> findByRaidIdAndPhotoId(UUID raidId, String photoId);
}
