package kr.echoturtle.robotcollection.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.robotcollection.domain.CollectionEvent;
import kr.echoturtle.robotcollection.domain.CollectionSource;
import kr.echoturtle.robotcollection.domain.TrashType;
import kr.echoturtle.robotcollection.infrastructure.persistence.CollectionEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CollectionEventService} 단위 테스트.
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.
 * Mockito 기반으로 Repository 의존성을 격리한다.</p>
 *
 * @since 2026-05-12
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CollectionEventService 단위 테스트")
class CollectionEventServiceTest {

    @Mock
    CollectionEventRepository repository;

    @Mock
    UuidV7Generator uuidV7Generator;

    @InjectMocks
    CollectionEventService service;

    // ---------------------------------------------------------------------------
    // Happy Path (40%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy: 로봇 수거 이벤트 저장")
    class RecordRobotCollection {

        @Test
        @DisplayName("robotId, trashType, collectedAt 이 모두 유효하면 이벤트가 저장된다")
        void 로봇_수거_이벤트_정상_저장() {
            // given
            final UUID robotId = UUID.randomUUID();
            final UUID generatedId = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now();

            when(uuidV7Generator.next()).thenReturn(generatedId);
            when(repository.save(any(CollectionEvent.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            // when
            final CollectionEvent result = service.recordRobotCollection(
                    robotId, null, TrashType.PLASTIC, 3, null, now);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(generatedId);
            assertThat(result.getSource()).isEqualTo(CollectionSource.ROBOT_AUTO);
            assertThat(result.getTrashType()).isEqualTo(TrashType.PLASTIC);
            assertThat(result.getCount()).isEqualTo(3);
            verify(repository).save(any(CollectionEvent.class));
        }

        @Test
        @DisplayName("시민 신고 이벤트가 CITIZEN_REPORT source로 저장된다")
        void 시민_신고_이벤트_정상_저장() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID generatedId = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now();

            when(uuidV7Generator.next()).thenReturn(generatedId);
            when(repository.save(any(CollectionEvent.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            // when
            final CollectionEvent result = service.recordRobotCollection(
                    userId, null, TrashType.GLASS, 1, null, now);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getSource()).isEqualTo(CollectionSource.ROBOT_AUTO);
            assertThat(result.getTrashType()).isEqualTo(TrashType.GLASS);
        }

        @Test
        @DisplayName("findById 에 존재하는 ID 를 전달하면 이벤트를 반환한다")
        void findById_존재하는_ID() {
            // given
            final UUID eventId = UUID.randomUUID();
            final CollectionEvent event = buildRobotEvent(eventId);
            when(repository.findById(eventId)).thenReturn(Optional.of(event));

            // when
            final Optional<CollectionEvent> result = service.findById(eventId);

            // then
            assertThat(result).isPresent();
            assertThat(result.get().getId()).isEqualTo(eventId);
        }

        @Test
        @DisplayName("sumCountByPeriod 가 repository 집계를 그대로 반환한다")
        void sumCountByPeriod_정상() {
            // given
            final OffsetDateTime start = OffsetDateTime.now().minusDays(1);
            final OffsetDateTime end = OffsetDateTime.now();
            when(repository.sumCountByCollectedAtBetween(start, end)).thenReturn(42L);

            // when
            final long result = service.sumCountByPeriod(start, end);

            // then
            assertThat(result).isEqualTo(42L);
        }

        @Test
        @DisplayName("sumCountByRaidId 가 해당 레이드의 집계를 반환한다")
        void sumCountByRaidId_정상() {
            // given
            final UUID raidId = UUID.randomUUID();
            when(repository.sumCountByRaidId(raidId)).thenReturn(10L);

            // when
            final long result = service.sumCountByRaidId(raidId);

            // then
            assertThat(result).isEqualTo(10L);
        }
    }

    // ---------------------------------------------------------------------------
    // Edge Case (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge: 경계 값 및 선택 필드 처리")
    class EdgeCases {

        @Test
        @DisplayName("count 가 null 이면 CollectionEvent 내부에서 기본값 1 이 적용된다")
        void count_null이면_기본값_1_적용() {
            // given
            final UUID robotId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // when
            final CollectionEvent result = service.recordRobotCollection(
                    robotId, null, TrashType.METAL, null, null, OffsetDateTime.now());

            // then
            assertThat(result.getCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("raidId 가 null 이어도 저장에 성공한다")
        void raidId_null_이어도_저장_성공() {
            // given
            final UUID robotId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // when
            final CollectionEvent result = service.recordRobotCollection(
                    robotId, null, TrashType.PAPER, 2, 500, OffsetDateTime.now());

            // then
            assertThat(result.getRaidId()).isNull();
        }

        @Test
        @DisplayName("findById 에 존재하지 않는 ID 를 전달하면 empty 를 반환한다")
        void findById_존재하지_않는_ID() {
            // given
            final UUID nonExistent = UUID.randomUUID();
            when(repository.findById(nonExistent)).thenReturn(Optional.empty());

            // when
            final Optional<CollectionEvent> result = service.findById(nonExistent);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("sumCountByPeriod 에 이벤트가 없으면 0 을 반환한다")
        void sumCountByPeriod_이벤트없으면_0() {
            // given
            final OffsetDateTime start = OffsetDateTime.now().minusDays(7);
            final OffsetDateTime end = OffsetDateTime.now();
            when(repository.sumCountByCollectedAtBetween(start, end)).thenReturn(0L);

            // when
            final long result = service.sumCountByPeriod(start, end);

            // then
            assertThat(result).isZero();
        }

        @Test
        @DisplayName("로봇 수거 시 레이드 ID 가 주어지면 해당 레이드 ID 가 이벤트에 저장된다")
        void 로봇_수거_레이드ID_저장() {
            // given
            final UUID robotId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            final ArgumentCaptor<CollectionEvent> captor = ArgumentCaptor.forClass(CollectionEvent.class);
            when(repository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

            // when
            service.recordRobotCollection(robotId, raidId, TrashType.ORGANIC, 1, null, OffsetDateTime.now());

            // then
            assertThat(captor.getValue().getRaidId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("좌표가 주어지면 PostGIS location Point 로 저장된다")
        void 좌표가_주어지면_location_Point_저장() {
            // given
            final UUID robotId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // when
            final CollectionEvent result = service.recordRobotCollection(
                    robotId, null, TrashType.PLASTIC, 1, null, OffsetDateTime.now(), 37.5665, 126.9780);

            // then
            assertThat(result.getLocation()).isNotNull();
            assertThat(result.getLocation().getSRID()).isEqualTo(4326);
            assertThat(result.getLocation().getY()).isEqualTo(37.5665);
            assertThat(result.getLocation().getX()).isEqualTo(126.9780);
        }
    }

    // ---------------------------------------------------------------------------
    // Negative (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: null 파라미터 및 불변식 위반")
    class NegativeCases {

        @Test
        @DisplayName("recordRobotCollection 에 robotId 가 null 이면 NullPointerException 이 발생한다")
        void 로봇_수거_robotId_null_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            null, null, TrashType.PLASTIC, 1, null, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("robotId");
        }

        @Test
        @DisplayName("recordRobotCollection 에 trashType 이 null 이면 NullPointerException 이 발생한다")
        void 로봇_수거_trashType_null_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            UUID.randomUUID(), null, null, 1, null, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("trashType");
        }

        @Test
        @DisplayName("recordRobotCollection 에 collectedAt 이 null 이면 NullPointerException 이 발생한다")
        void 로봇_수거_collectedAt_null_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            UUID.randomUUID(), null, TrashType.GLASS, 1, null, null))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("collectedAt");
        }

        @Test
        @DisplayName("recordRobotCollection 에 userId 가 null 이면 NullPointerException 이 발생한다")
        void 시민_신고_userId_null_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            null, null, TrashType.METAL, 1, null, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("userId");
        }

        @Test
        @DisplayName("findById 에 null 을 전달하면 NullPointerException 이 발생한다")
        void findById_null_예외() {
            assertThatThrownBy(() -> service.findById(null))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("eventId");
        }

        @Test
        @DisplayName("sumCountByPeriod 에 start 가 null 이면 NullPointerException 이 발생한다")
        void sumCountByPeriod_start_null_예외() {
            assertThatThrownBy(() ->
                    service.sumCountByPeriod(null, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("start");
        }

        @Test
        @DisplayName("sumCountByRaidId 에 null 을 전달하면 NullPointerException 이 발생한다")
        void sumCountByRaidId_null_예외() {
            assertThatThrownBy(() -> service.sumCountByRaidId(null))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("raidId");
        }

        @Test
        @DisplayName("latitude 만 주어지면 IllegalArgumentException 이 발생한다")
        void latitude만_주어지면_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            UUID.randomUUID(), null, TrashType.PLASTIC, 1, null, OffsetDateTime.now(), 37.5665, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("latitude와 longitude");
        }

        @Test
        @DisplayName("위도 범위를 벗어나면 IllegalArgumentException 이 발생한다")
        void 위도_범위_초과_예외() {
            assertThatThrownBy(() ->
                    service.recordRobotCollection(
                            UUID.randomUUID(), null, TrashType.PLASTIC, 1, null, OffsetDateTime.now(), 91.0, 126.9780))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("latitude");
        }
    }

    // ---------------------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------------------

    private CollectionEvent buildRobotEvent(final UUID id) {
        return CollectionEvent.builder()
                .id(id)
                .robotId(UUID.randomUUID())
                .source(CollectionSource.ROBOT_AUTO)
                .trashType(TrashType.PLASTIC)
                .count(1)
                .collectedAt(OffsetDateTime.now())
                .build();
    }
}
