package kr.echoturtle.robotdevice;

import java.util.UUID;
import kr.echoturtle.robotdevice.config.JpaConfig;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * robot-device-service JPA Slice + Flyway 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 컨테이너를 사용하여 Flyway 마이그레이션 → Repository 동작을 검증한다.</p>
 */
@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@Tag("integration")
@DisplayName("RobotDevice Repository 통합 테스트")
class RobotDeviceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void props(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                pg.getJdbcUrl() + "?currentSchema=robot_device&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "robot_device");
        registry.add("spring.flyway.schemas", () -> "robot_device");
        registry.add("spring.flyway.default-schema", () -> "robot_device");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @Autowired
    RobotDeviceRepository robotDeviceRepository;

    @Nested
    @DisplayName("Flyway 마이그레이션 후 기본 CRUD")
    class BasicCrud {

        @Test
        @DisplayName("Happy: Flyway 마이그레이션 완료 후 컨텍스트가 정상 로드된다")
        void happy_contextLoads() {
            assertThat(robotDeviceRepository).isNotNull();
        }

        @Test
        @DisplayName("Happy: 디바이스를 저장하고 ID로 조회하면 동일 엔티티를 반환한다")
        void happy_saveAndFindById_returnsEntity() {
            // Given
            final UUID id = UUID.randomUUID();
            final RobotDevice device = RobotDevice.builder()
                    .id(id)
                    .robotCode("TURTLE-001")
                    .serialNumber("SN-TEST-001")
                    .name("통합테스트로봇")
                    .status(RobotDeviceStatus.OFFLINE)
                    .build();

            // When
            robotDeviceRepository.save(device);
            final var found = robotDeviceRepository.findById(id);

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getRobotCode()).isEqualTo("TURTLE-001");
            assertThat(found.get().getStatus()).isEqualTo(RobotDeviceStatus.OFFLINE);
        }

        @Test
        @DisplayName("Happy: 시리얼 번호로 디바이스를 조회할 수 있다")
        void happy_findBySerialNumber_returnsDevice() {
            // Given
            final RobotDevice device = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-002")
                    .serialNumber("SN-SERIAL-FIND")
                    .name("시리얼조회로봇")
                    .status(RobotDeviceStatus.IDLE)
                    .build();
            robotDeviceRepository.save(device);

            // When
            final var found = robotDeviceRepository.findBySerialNumber("SN-SERIAL-FIND");

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getRobotCode()).isEqualTo("TURTLE-002");
        }

        @Test
        @DisplayName("Happy: 상태별 조회 시 COLLECTING 상태 디바이스만 반환한다")
        void happy_findByStatus_returnsFilteredDevices() {
            // Given
            final RobotDevice collecting = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-003")
                    .serialNumber("SN-COLL-001")
                    .name("수거로봇")
                    .status(RobotDeviceStatus.COLLECTING)
                    .build();
            final RobotDevice idle = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-004")
                    .serialNumber("SN-IDLE-001")
                    .name("대기로봇")
                    .status(RobotDeviceStatus.IDLE)
                    .build();
            robotDeviceRepository.save(collecting);
            robotDeviceRepository.save(idle);

            // When
            final var result = robotDeviceRepository.findByStatus(RobotDeviceStatus.COLLECTING);

            // Then
            assertThat(result).isNotEmpty()
                    .allMatch(d -> d.getStatus() == RobotDeviceStatus.COLLECTING);
        }

        @Test
        @DisplayName("Edge: 존재하지 않는 시리얼 번호 조회 시 빈 Optional을 반환한다")
        void edge_findBySerialNumber_notExists_returnsEmpty() {
            // When
            final var result = robotDeviceRepository.findBySerialNumber("NONEXISTENT-SN");

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Negative: robotCode 중복 저장 시 DataIntegrityViolationException이 발생한다")
        void negative_duplicateRobotCode_throwsException() {
            // Given
            final RobotDevice first = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-DUP")
                    .serialNumber("SN-DUP-001")
                    .name("중복로봇1")
                    .status(RobotDeviceStatus.OFFLINE)
                    .build();
            robotDeviceRepository.save(first);
            robotDeviceRepository.flush();

            final RobotDevice duplicate = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-DUP")
                    .serialNumber("SN-DUP-002")
                    .name("중복로봇2")
                    .status(RobotDeviceStatus.OFFLINE)
                    .build();

            // When & Then
            org.junit.jupiter.api.Assertions.assertThrows(
                    Exception.class,
                    () -> {
                        robotDeviceRepository.save(duplicate);
                        robotDeviceRepository.flush();
                    }
            );
        }
    }
}
