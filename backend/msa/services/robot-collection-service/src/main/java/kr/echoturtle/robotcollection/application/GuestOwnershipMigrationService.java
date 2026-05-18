package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.infrastructure.persistence.ProcessedEventIdEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.ProcessedEventIdRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 게스트 활동 소유권 마이그레이션 서비스 (robot-collection-service).
 *
 * <p>{@code user.guest.claimed.v1} 이벤트 수신 시 robot_collection 스키마 내
 * {@code guestUserId} 를 참조하는 테이블의 {@code user_id} 컬럼을 {@code userId} 로 갱신한다.</p>
 *
 * <p><b>대상 테이블</b>:
 * <ul>
 *   <li>{@code collection_events.user_id} — {@code CITIZEN_REPORT} 소스 행만 non-null 이므로
 *       단순 UPDATE 로 처리한다. 동일 (raid_id, user_id) 복합 유니크 제약이 없으므로 충돌 없음.</li>
 * </ul>
 * </p>
 *
 * <p><b>멱등성</b>: {@link ProcessedEventIdEntity} PK INSERT 로 중복 이벤트를 원자적으로 차단한다.</p>
 *
 * <p><b>트랜잭션 원자성</b>: UPDATE + {@code processed_event_id} INSERT 는 단일 트랜잭션 안에서 수행된다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuestOwnershipMigrationService {

    private final JdbcTemplate jdbcTemplate;
    private final ProcessedEventIdRepository processedEventIdRepository;

    /**
     * 게스트 사용자의 robot-collection 활동 소유권을 등록 사용자로 이전한다.
     *
     * <p>멱등성 INSERT 가 성공한 경우에만 마이그레이션을 수행한다.
     * PK 충돌 시 {@link DataIntegrityViolationException} 이 발생하여 caller 가 silent skip 처리한다.</p>
     *
     * @param eventId     CloudEvents 봉투 id (멱등성 키)
     * @param userId      자격을 흡수한 등록 사용자 ID (신규 소유자)
     * @param guestUserId 흡수된 게스트 사용자 ID (이전 소유자)
     * @param processedAt 처리 완료 일시
     * @throws DataIntegrityViolationException 동일 eventId 가 이미 처리된 경우 (멱등성 차단)
     * @since 2026-05-19
     */
    @Transactional
    public void migrate(
            final UUID eventId,
            final UUID userId,
            final UUID guestUserId,
            final OffsetDateTime processedAt) {

        // ─── 멱등성 INSERT (PK 충돌 시 DataIntegrityViolationException → caller skip) ──────
        this.processedEventIdRepository.save(ProcessedEventIdEntity.of(eventId, processedAt));
        this.processedEventIdRepository.flush();

        // ─── collection_events.user_id 갱신 ─────────────────────────────────────────────
        final int updated = this.jdbcTemplate.update("""
                UPDATE robot_collection.collection_events
                SET user_id = ?
                WHERE user_id = ?
                """, userId, guestUserId);

        log.info("robot-collection 소유권 마이그레이션 완료: eventId={}, userId={}, guestUserId={}, updatedRows={}",
                eventId, userId, guestUserId, updated);
    }
}
