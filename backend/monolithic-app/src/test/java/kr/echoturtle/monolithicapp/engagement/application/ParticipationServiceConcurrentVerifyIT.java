package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * QR 동시 인증 TOCTOU 방어 통합 테스트.
 *
 * <p>V2 마이그레이션으로 추가된 partial UNIQUE index
 * {@code uq_engagement_participation_qr_token_used}가 동시 스캔 race를
 * DB 레벨에서 방어하는지 검증한다.</p>
 *
 * <p>활성화 전제: Epic 02 Story 11.3 Testcontainers 인프라 도입 완료 후 {@code @Disabled} 제거.
 * Docker 데몬 구동 및 {@code org.testcontainers:postgresql} 의존성이 필요하다.</p>
 *
 * @since 2026-04-25
 */
@Disabled("Epic 02 Story 11.3 Testcontainers 인프라 도입 완료 후 활성화")
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class ParticipationServiceConcurrentVerifyIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("echoturtle_test")
            .withUsername("test")
            .withPassword("test")
            .withReuse(true);

    /**
     * Testcontainers PostgreSQL 컨테이너 속성을 Spring Context에 주입한다.
     *
     * @param registry DynamicPropertyRegistry
     */
    @DynamicPropertySource
    static void overrideDataSourceProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> postgres.getJdbcUrl() + "?reWriteBatchedInserts=true&prepareThreshold=0");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private UserService userService;

    @Autowired
    private RaidRepository raidRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Nested
    @DisplayName("동시 QR 인증 TOCTOU race 검증")
    class ConcurrentVerify {

        @Test
        @DisplayName("같은 QR 토큰으로 두 스레드가 동시에 verify 호출 시 한 건만 성공한다")
        void verify_concurrentCallsWithSameQrToken_onlyOneSucceeds() throws Exception {
            // given: SCHEDULED 상태 레이드 1개 저장
            final Raid raid = raidRepository.save(Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.OFFICIAL)
                    .status(RaidStatus.SCHEDULED)
                    .title("동시성 테스트 레이드")
                    .capacity(10)
                    .scheduledAt(OffsetDateTime.now().plusDays(1))
                    .build());

            // given: 두 사용자(게스트)가 각각 레이드에 참여 신청
            final UserResponse user1 = userService.createGuest(new GuestProvisionCommand(null));
            final UserResponse user2 = userService.createGuest(new GuestProvisionCommand(null));

            final ParticipationResponse p1 = participationService.apply(raid.getId(), user1.id());
            final ParticipationResponse p2 = participationService.apply(raid.getId(), user2.id());

            // given: 동일한 QR 토큰 (TOCTOU 시나리오 — 같은 물리 QR이 두 단말에서 동시 스캔)
            final String sharedQrToken = "QR-RACE-TOKEN-" + UUID.randomUUID();
            final QrVerifyRequest req = new QrVerifyRequest(sharedQrToken);

            // when: 두 스레드에서 같은 QR 토큰으로 동시 verify 호출
            final ExecutorService pool = Executors.newFixedThreadPool(2);
            final List<Callable<Object>> tasks = List.of(
                    () -> verifyQuietly(p1.id(), req, user1.id()),
                    () -> verifyQuietly(p2.id(), req, user2.id())
            );

            final List<Future<Object>> futures = pool.invokeAll(tasks);
            pool.shutdown();

            // then: 두 결과 중 정확히 1건은 성공(ParticipationResponse), 1건은 예외(Throwable)
            final List<Object> results = new ArrayList<>();
            for (final Future<Object> f : futures) {
                results.add(f.get());
            }

            final long successCount = results.stream()
                    .filter(r -> r instanceof ParticipationResponse)
                    .count();
            final long failureCount = results.stream()
                    .filter(r -> r instanceof Throwable)
                    .count();

            assertThat(successCount).as("성공 건수는 정확히 1건이어야 한다").isEqualTo(1);
            assertThat(failureCount).as("실패 건수는 정확히 1건이어야 한다").isEqualTo(1);

            // then: DB에 sharedQrToken 을 사용한 참여는 정확히 1건만 존재
            final long dbCount = participationRepository.findAll().stream()
                    .filter(p -> sharedQrToken.equals(p.getQrTokenUsed()))
                    .count();
            assertThat(dbCount).as("동일 QR 토큰을 사용한 참여 행은 DB 에 1건만 존재해야 한다").isEqualTo(1);
        }
    }

    /**
     * verify 를 호출하여 성공 시 결과를, 예외 발생 시 Throwable 을 반환한다.
     *
     * <p>ExecutorService 작업 내 예외를 {@link Future#get} 호출 시 unwrap하기 위한 헬퍼이다.</p>
     *
     * @param participationId 인증할 참여 ID
     * @param req             QR 인증 요청
     * @return 성공 시 ParticipationResponse, 실패 시 발생한 Throwable
     */
    private Object verifyQuietly(final UUID participationId, final QrVerifyRequest req, final UUID actorId) {
        try {
            return participationService.verify(participationId, req, actorId);
        } catch (final Exception e) {
            return e;
        }
    }
}
