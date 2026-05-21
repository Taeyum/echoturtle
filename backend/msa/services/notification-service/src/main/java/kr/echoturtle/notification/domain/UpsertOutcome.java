package kr.echoturtle.notification.domain;

import java.util.UUID;

/**
 * Push 구독 upsert 결과를 나타내는 sealed 타입.
 *
 * <p>native {@code INSERT ... ON CONFLICT ... RETURNING} 결과가 신규 삽입인지
 * 기존 row 갱신인지를 타입 수준에서 구분한다. 호출자는 pattern matching switch 로
 * 두 경우를 exhaustive 하게 처리해야 한다.</p>
 *
 * @since 2026-05-17
 */
public sealed interface UpsertOutcome permits UpsertOutcome.Inserted, UpsertOutcome.Updated {

    /**
     * 결과 row 의 ID 를 반환한다.
     *
     * @return 저장된 row 의 UUID
     * @since 2026-05-17
     */
    UUID id();

    /**
     * 신규 삽입 결과.
     *
     * @param id 신규 삽입된 row 의 ID
     * @since 2026-05-17
     */
    record Inserted(UUID id) implements UpsertOutcome {
    }

    /**
     * 기존 row 갱신 결과.
     *
     * @param id 갱신된 row 의 ID
     * @since 2026-05-17
     */
    record Updated(UUID id) implements UpsertOutcome {
    }
}
