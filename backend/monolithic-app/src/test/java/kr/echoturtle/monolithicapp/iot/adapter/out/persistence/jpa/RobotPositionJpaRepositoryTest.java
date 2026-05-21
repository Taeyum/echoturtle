package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link RobotPositionRepositoryAdapter} stale guard UPSERT 단위 테스트.
 *
 * <p>역전된 {@code observedAt} 이 도착해도 {@code upsertByDeviceId} 호출 자체는 수행되며,
 * stale guard 는 DB 레벨에서 처리된다는 점을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotPositionRepositoryAdapter stale guard")
class RobotPositionJpaRepositoryTest {

    @Mock
    private RobotPositionJpaRepository jpaRepository;

    @InjectMocks
    private RobotPositionRepositoryAdapter sut;

    private static final String DEVICE_ID = "robot-rt-001";

    private RobotPosition buildPosition(final OffsetDateTime observedAt) {
        return new RobotPosition(
                UUID.randomUUID(),
                DEVICE_ID,
                "map",
                1.0, 2.0, 0.0,
                0.5,
                observedAt
        );
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("최신 observedAt 를 가진 위치 정보를 UPSERT 호출에 전달한다")
        void upsert_newPosition_callsUpsert() {
            // given
            final OffsetDateTime now = OffsetDateTime.now();
            final RobotPosition position = buildPosition(now);

            // when
            sut.upsert(position);

            // then
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    eq(position.getId()),
                    eq(DEVICE_ID),
                    eq("map"),
                    anyDouble(),
                    anyDouble(),
                    anyDouble(),
                    any(),
                    eq(now),
                    any(OffsetDateTime.class)
            );
        }

        @Test
        @DisplayName("receivedAt 은 현재 시각으로 자동 설정된다")
        void upsert_receivedAtIsSetToNow() {
            // given
            final OffsetDateTime before = OffsetDateTime.now().minusSeconds(1);
            final RobotPosition position = buildPosition(OffsetDateTime.now());

            // when
            sut.upsert(position);

            // then
            final ArgumentCaptor<OffsetDateTime> receivedAtCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(jpaRepository).upsertByDeviceId(
                    any(), any(), any(),
                    anyDouble(), anyDouble(), anyDouble(),
                    any(),
                    any(OffsetDateTime.class),
                    receivedAtCaptor.capture()
            );
            assertThat(receivedAtCaptor.getValue()).isAfterOrEqualTo(before);
        }
    }

    @Nested
    @DisplayName("Stale Guard — 역전 케이스")
    class StaleGuardCase {

        @Test
        @DisplayName("과거 observedAt 을 가진 위치도 upsertByDeviceId 를 호출한다 (stale guard 는 DB 레벨)")
        void upsert_staleObservedAt_stillCallsUpsert() {
            // given
            final OffsetDateTime oldTime = OffsetDateTime.now().minusMinutes(10);
            final RobotPosition stalePosition = buildPosition(oldTime);

            // when
            sut.upsert(stalePosition);

            // then — adapter 는 stale guard 를 직접 판단하지 않고 DB 에 위임
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    any(), eq(DEVICE_ID), any(),
                    anyDouble(), anyDouble(), anyDouble(),
                    any(),
                    eq(oldTime), any(OffsetDateTime.class)
            );
        }
    }

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        @Test
        @DisplayName("yaw 가 null 인 위치도 정상 전달한다")
        void upsert_nullYaw_passesNullToRepository() {
            // given
            final RobotPosition position = new RobotPosition(
                    UUID.randomUUID(), DEVICE_ID, "odom",
                    0.0, 0.0, 0.0, null, OffsetDateTime.now()
            );

            // when
            sut.upsert(position);

            // then
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    any(), any(), eq("odom"),
                    anyDouble(), anyDouble(), anyDouble(),
                    isNull(),
                    any(OffsetDateTime.class), any(OffsetDateTime.class)
            );
        }
    }
}
