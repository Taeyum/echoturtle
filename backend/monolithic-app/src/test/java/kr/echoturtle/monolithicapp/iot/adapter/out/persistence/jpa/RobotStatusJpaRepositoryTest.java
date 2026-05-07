package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.RobotState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link RobotStatusRepositoryAdapter} stale guard UPSERT 단위 테스트.
 *
 * <p>{@code status_ordered_at} 역전 케이스와 정상 케이스를 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotStatusRepositoryAdapter stale guard")
class RobotStatusJpaRepositoryTest {

    @Mock
    private RobotStatusJpaRepository jpaRepository;

    @InjectMocks
    private RobotStatusRepositoryAdapter sut;

    private static final String DEVICE_ID = "robot-rt-001";

    private RobotStatus buildStatus(final RobotState state, final OffsetDateTime observedAt) {
        final OffsetDateTime receivedAt = OffsetDateTime.now();
        final OffsetDateTime statusOrderedAt = (state == RobotState.DISCONNECTED) ? receivedAt : observedAt;
        return new RobotStatus(UUID.randomUUID(), DEVICE_ID, state, 85, observedAt, receivedAt, statusOrderedAt);
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("정상 status 수신 시 statusOrderedAt 은 observedAt 과 동일하게 전달된다")
        void upsert_normalStatus_statusOrderedAtEqualsObservedAt() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now();
            final RobotStatus status = buildStatus(RobotState.IDLE, observedAt);

            // when
            sut.upsert(status);

            // then
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    eq(status.getId()),
                    eq(DEVICE_ID),
                    eq("IDLE"),
                    eq(85),
                    isNull(),
                    eq(observedAt),
                    any(OffsetDateTime.class),
                    eq(observedAt)
            );
        }

        @Test
        @DisplayName("receivedAt 은 도메인 객체에서 전달된 값이 사용된다")
        void upsert_receivedAtIsPassedFromDomain() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(5);
            final OffsetDateTime receivedAt = OffsetDateTime.now();
            final RobotStatus status = new RobotStatus(
                    UUID.randomUUID(), DEVICE_ID, RobotState.MOVING, 70,
                    observedAt, receivedAt, observedAt);

            // when
            sut.upsert(status);

            // then
            verify(jpaRepository).upsertByDeviceId(
                    any(), any(), any(), any(), any(),
                    eq(observedAt),
                    eq(receivedAt),
                    eq(observedAt)
            );
        }
    }

    @Nested
    @DisplayName("Stale Guard — 역전 케이스")
    class StaleGuardCase {

        @Test
        @DisplayName("과거 observedAt 을 가진 status 도 upsertByDeviceId 를 호출한다 (stale guard 는 DB 레벨)")
        void upsert_staleObservedAt_stillCallsUpsert() {
            // given
            final OffsetDateTime oldTime = OffsetDateTime.now().minusMinutes(5);
            final RobotStatus staleStatus = buildStatus(RobotState.CHARGING, oldTime);

            // when
            sut.upsert(staleStatus);

            // then
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    any(), eq(DEVICE_ID), any(), any(), any(),
                    eq(oldTime), any(OffsetDateTime.class), eq(oldTime)
            );
        }
    }

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        @Test
        @DisplayName("batteryPct 가 null 인 DISCONNECTED 상태도 정상 처리한다")
        void upsert_disconnectedWithNullBattery_passesNullBatteryToRepository() {
            // given
            final OffsetDateTime receivedAt = OffsetDateTime.now();
            final RobotStatus disconnected = new RobotStatus(
                    UUID.randomUUID(), DEVICE_ID, RobotState.DISCONNECTED, null,
                    OffsetDateTime.now(), receivedAt, receivedAt);

            // when
            sut.upsert(disconnected);

            // then
            verify(jpaRepository, times(1)).upsertByDeviceId(
                    any(), any(), eq("DISCONNECTED"),
                    isNull(), any(), any(), any(), any()
            );
        }
    }
}
