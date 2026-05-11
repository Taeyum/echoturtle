package kr.echoturtle.common.domain;

import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.impl.TimeBasedEpochGenerator;
import java.util.UUID;

/**
 * UUIDv7 발급기 — 시간 순서 보존 + B-Tree 인덱스 효율성.
 *
 * <p>모든 도메인 Service의 ID 발급은 본 Bean을 통해 수행한다.</p>
 * <p>V1 schema의 모든 PK 컬럼은 UUID 타입이며, 애플리케이션에서 발급한다 (DB 시퀀스 미사용).</p>
 *
 * <p>본 Bean은 singleton scope로 사용할 수 있다 (thread-safe).
 * 내부적으로 {@link com.fasterxml.uuid.impl.TimeBasedEpochGenerator}가
 * {@code ReentrantLock}으로 동시 접근을 제어하며, java-uuid-generator 5.1.0 기준으로
 * thread-safe가 보장된다.</p>
 *
 * <p>Bean 등록은 {@link CommonDomainAutoConfiguration}이 담당한다.</p>
 *
 * @since 2026-04-23
 */
public class UuidV7Generator {

    private final TimeBasedEpochGenerator generator = Generators.timeBasedEpochGenerator();

    /**
     * 새 UUIDv7을 1개 발급한다.
     *
     * @return 시간 순서를 보존한 UUID
     */
    public UUID next() {
        return this.generator.generate();
    }
}
