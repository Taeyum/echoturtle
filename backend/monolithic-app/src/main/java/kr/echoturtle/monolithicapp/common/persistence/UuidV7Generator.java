package kr.echoturtle.monolithicapp.common.persistence;

import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.impl.TimeBasedEpochGenerator;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * UUIDv7 발급기 — 시간 순서 보존 + B-Tree 인덱스 효율성.
 *
 * <p>모든 도메인 Service의 ID 발급은 본 Bean을 통해 수행한다.</p>
 * <p>V1 schema의 모든 PK 컬럼은 UUID 타입이며, 애플리케이션에서 발급한다 (DB 시퀀스 미사용).</p>
 *
 * @since 2026-04-23
 */
@Component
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
