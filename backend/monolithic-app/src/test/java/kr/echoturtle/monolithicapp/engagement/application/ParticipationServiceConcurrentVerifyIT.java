package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.iot._support.IotMongoTimeSeriesInitializer;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@ActiveProfiles("test")
@DisplayName("QR verification PostgreSQL integration test")
class ParticipationServiceConcurrentVerifyIT {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_verification_test")
            .withUsername("test")
            .withPassword("test")
            .withReuse(false);

    @Container
    static final MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    static {
        postgres.start();
        mongo.start();
        IotMongoTimeSeriesInitializer.ensureCollection(mongo);
    }

    @DynamicPropertySource
    static void overrideDataSourceProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> postgres.getJdbcUrl() + "?reWriteBatchedInserts=true&prepareThreshold=0");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.data.mongodb.database", () -> "test");
    }

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private UserService userService;

    @Autowired
    private RaidRepository raidRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QrTokenHasher qrTokenHasher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private NotificationProducerPort notificationProducerPort;

    @MockitoBean
    private TurtleExperienceService turtleExperienceService;

    @AfterEach
    void cleanUp() {
        this.participationRepository.deleteAll();
        this.raidRepository.deleteAll();
        this.userRepository.deleteAll();
    }

    @Nested
    @DisplayName("active QR token verification")
    class ActiveQrTokenVerification {

        @Test
        @DisplayName("same active QR token can verify different participations")
        void verify_sameActiveQrTokenForDifferentParticipations_succeeds() {
            final String rawQrToken = "QR-MULTI-" + UUID.randomUUID();
            final Raid raid = saveActiveRaid(rawQrToken);
            final UserResponse user1 = createGuest();
            final UserResponse user2 = createGuest();
            final ParticipationResponse p1 = participationService.apply(raid.getId(), user1.id());
            final ParticipationResponse p2 = participationService.apply(raid.getId(), user2.id());

            final ParticipationResponse verified1 =
                    participationService.verify(p1.id(), new QrVerifyRequest(rawQrToken), user1.id());
            final ParticipationResponse verified2 =
                    participationService.verify(p2.id(), new QrVerifyRequest(rawQrToken), user2.id());

            assertThat(verified1.status()).isEqualTo(ParticipationStatus.VERIFIED);
            assertThat(verified2.status()).isEqualTo(ParticipationStatus.VERIFIED);

            final String expectedHash = qrTokenHasher.hash(rawQrToken);
            assertThat(participationRepository.findAll())
                    .extracting(Participation::getQrTokenUsed)
                    .containsExactlyInAnyOrder(expectedHash, expectedHash);
        }

        @Test
        @DisplayName("old QR token is rejected after host reissues active session")
        void verify_oldQrTokenAfterReissue_rejected() {
            final String oldRawQrToken = "QR-OLD-" + UUID.randomUUID();
            final String newRawQrToken = "QR-NEW-" + UUID.randomUUID();
            final Raid raid = saveActiveRaid(oldRawQrToken);
            final UserResponse user = createGuest();
            final ParticipationResponse participation = participationService.apply(raid.getId(), user.id());
            reissueActiveQrToken(raid.getId(), newRawQrToken);

            assertThatThrownBy(() -> participationService.verify(
                    participation.id(),
                    new QrVerifyRequest(oldRawQrToken),
                    user.id()
            )).isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.INVALID_QR_TOKEN));

            final ParticipationResponse verified = participationService.verify(
                    participation.id(),
                    new QrVerifyRequest(newRawQrToken),
                    user.id()
            );
            assertThat(verified.status()).isEqualTo(ParticipationStatus.VERIFIED);
        }
    }

    @Nested
    @DisplayName("concurrent verification")
    class ConcurrentVerification {

        @Test
        @DisplayName("same participation concurrent verify succeeds once")
        void verify_sameParticipationConcurrently_onlyOneSucceeds() throws Exception {
            final String rawQrToken = "QR-RACE-" + UUID.randomUUID();
            final Raid raid = saveActiveRaid(rawQrToken);
            final UserResponse user = createGuest();
            final ParticipationResponse participation = participationService.apply(raid.getId(), user.id());
            final QrVerifyRequest request = new QrVerifyRequest(rawQrToken);
            final CountDownLatch startGate = new CountDownLatch(1);
            final ExecutorService pool = Executors.newFixedThreadPool(2);

            final List<Callable<Object>> tasks = List.of(
                    () -> verifyQuietly(startGate, participation.id(), request, user.id()),
                    () -> verifyQuietly(startGate, participation.id(), request, user.id())
            );
            final List<Future<Object>> futures = new ArrayList<>();
            for (final Callable<Object> task : tasks) {
                futures.add(pool.submit(task));
            }
            startGate.countDown();
            pool.shutdown();

            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

            final List<Object> results = new ArrayList<>();
            for (final Future<Object> future : futures) {
                results.add(future.get(1, TimeUnit.SECONDS));
            }

            assertThat(results.stream().filter(ParticipationResponse.class::isInstance).count()).isEqualTo(1);
            assertThat(results.stream()
                    .filter(BusinessException.class::isInstance)
                    .map(BusinessException.class::cast)
                    .map(BusinessException::getErrorCode))
                    .containsExactly(EngagementErrorCode.PARTICIPATION_ALREADY_VERIFIED);

            final Participation saved = participationRepository.findById(participation.id()).orElseThrow();
            assertThat(saved.getStatus()).isEqualTo(ParticipationStatus.VERIFIED);
            assertThat(saved.getQrTokenUsed()).isEqualTo(qrTokenHasher.hash(rawQrToken));
        }
    }

    @Nested
    @DisplayName("migration schema")
    class MigrationSchema {

        @Test
        @DisplayName("qr_token_used unique index is removed")
        void qrTokenUsedUniqueIndex_removed() {
            final Integer indexCount = jdbcTemplate.queryForObject("""
                    select count(*)
                    from pg_indexes
                    where schemaname = 'public'
                      and tablename = 'engagement_participation'
                      and indexname = 'uq_engagement_participation_qr_token_used'
                    """, Integer.class);

            assertThat(indexCount).isZero();
        }
    }

    private UserResponse createGuest() {
        return this.userService.createGuest(new GuestProvisionCommand(null));
    }

    private Raid saveActiveRaid(final String rawQrToken) {
        final OffsetDateTime now = OffsetDateTime.now();
        final Raid raid = Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title("QR verification test raid")
                .capacity(10)
                .scheduledAt(now.minusMinutes(10))
                .endAt(now.plusHours(2))
                .build();
        raid.activate(now.minusMinutes(1));
        raid.issueActiveQrTokenHash(
                this.qrTokenHasher.hash(rawQrToken),
                now.minusMinutes(1),
                now.plusMinutes(30)
        );
        return this.raidRepository.saveAndFlush(raid);
    }

    private void reissueActiveQrToken(final UUID raidId, final String rawQrToken) {
        final OffsetDateTime now = OffsetDateTime.now();
        final Raid raid = this.raidRepository.findById(raidId).orElseThrow();
        raid.issueActiveQrTokenHash(
                this.qrTokenHasher.hash(rawQrToken),
                now,
                now.plusMinutes(30)
        );
        this.raidRepository.saveAndFlush(raid);
    }

    private Object verifyQuietly(
            final CountDownLatch startGate,
            final UUID participationId,
            final QrVerifyRequest req,
            final UUID actorId) throws InterruptedException {
        startGate.await();
        try {
            return participationService.verify(participationId, req, actorId);
        } catch (final Exception e) {
            return e;
        }
    }
}
