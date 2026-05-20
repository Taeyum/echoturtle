package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * 사용자 활동 로그 JPA Repository.
 *
 * <p>UUIDv7 {@code id} 기준 cursor pagination 을 지원한다. 첫 페이지 요청은
 * {@link #findByUserIdOrderByIdDesc} 로, 후속 페이지는
 * {@link #findByUserIdAndIdLessThanOrderByIdDesc} 로 처리한다. {@code id DESC} 만으로
 * 시간 순 정렬이 보장되어 occurred_at cursor 대비 동시성/중복 문제가 적다.</p>
 *
 * @since 2026-05-19
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {

    /**
     * cursor 첫 요청 — 사용자의 최근 활동을 limit 건 반환한다.
     *
     * @param userId 사용자 ID
     * @param limit  최대 반환 건수 (보통 페이지 크기 + 1)
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-05-19
     */
    List<ActivityLog> findByUserIdOrderByIdDesc(UUID userId, Limit limit);

    /**
     * cursor 후속 요청 — cursor 보다 이전 활동을 limit 건 반환한다.
     *
     * @param userId 사용자 ID
     * @param cursor 이전 페이지의 마지막 로그 ID (UUIDv7)
     * @param limit  최대 반환 건수 (보통 페이지 크기 + 1)
     * @return 활동 로그 목록 (id 내림차순)
     * @since 2026-05-19
     */
    List<ActivityLog> findByUserIdAndIdLessThanOrderByIdDesc(UUID userId, UUID cursor, Limit limit);

    /**
     * 사용자의 특정 ref_id 목록 + 특정 activity_type 목록에 해당하는 활동 로그를 일괄 조회한다.
     *
     * <p>{@code /users/me/participations} 응답 작성 시 참여별 earnedPoints 합산 source 로 사용한다.
     * {@code refId} 는 participation ID 로 해석되며, monolithic-app 의 동일 시그니처와 byte-equal 결과를
     * 반환하도록 column 매핑이 일치한다.</p>
     *
     * @param userId         사용자 ID
     * @param refIds         참조 ID 목록 (participation IDs 등)
     * @param activityTypes  활동 유형 목록
     * @return 활동 로그 목록 (정렬 없음, in-memory groupBy 로 합산)
     * @since 2026-05-20
     */
    List<ActivityLog> findByUserIdAndRefIdInAndActivityTypeIn(
            UUID userId, List<UUID> refIds, List<ActivityType> activityTypes);

    /**
     * 사용자의 특정 활동 유형 로그 건수를 반환한다.
     *
     * <p>뱃지 정책 평가 시 참여 신청 횟수 / QR 인증 횟수 / 주최 보너스 횟수 조회에 사용한다.</p>
     *
     * @param userId       사용자 ID
     * @param activityType 집계 대상 활동 유형
     * @return 해당 유형의 로그 건수
     * @since 2026-05-20
     */
    long countByUserIdAndActivityType(UUID userId, ActivityType activityType);

    /**
     * 사용자의 특정 활동 유형 로그를 발생 일시 내림차순으로 조회한다.
     *
     * <p>연속 인증 일수 계산 시 PARTICIPATION_VERIFIED 로그를 최신순으로 읽어
     * streak 을 누적 계산한다.</p>
     *
     * @param userId       사용자 ID
     * @param activityType 조회 대상 활동 유형
     * @return 발생 일시 내림차순 활동 로그 목록
     * @since 2026-05-20
     */
    List<ActivityLog> findByUserIdAndActivityTypeOrderByOccurredAtDesc(
            UUID userId, ActivityType activityType);
}
