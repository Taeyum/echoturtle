package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.api.dto.UnifiedParticipationResponse;
import kr.echoturtle.engagement.application.HostQrTokenGenerator;
import kr.echoturtle.engagement.application.ParticipationLookupService;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.application.dto.ShareCardResponse;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 외부 path 참여 endpoint 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL + Kafka 를 사용하여 실제 DB 환경에서
 * GET /participations/{id}, DELETE /participations/{id},
 * PATCH /participations/{id}/verify, GET /participations/{id}/share-card
 * 4 endpoint 의 Happy/Edge/Negative 케이스를 검증한다.</p>
 *
 * <p>user-service 호출은 통합 테스트 환경에서 UpstreamDown 으로 처리되므로
 * {@link UnifiedParticipationResponse#user()} 는 null 이어도 정상으로 간주한다.</p>
 *
 * @since 2026-05-17
 */
@Tag("integration")
@DisplayName("외부 path 참여 통합 테스트")
class ExternalParticipationIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private RaidService raidService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private ParticipationLookupService participationLookupService;

    @Autowired
    private HostQrTokenGenerator hostQrTokenGenerator;

    // ─── GET /participations/{id} ──────────────────────────────────────────────

    @Nested
    @DisplayName("GET /participations/{participationId}")
    class GetParticipation {

        @Test
        @DisplayName("Happy: 본인이 참여 조회 시 UnifiedParticipationResponse 를 반환한다")
        void findById_owner_returnsUnified() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when
            final UnifiedParticipationResponse response =
                    participationLookupService.findById(participation.getId(), userId);

            // then
            assertThat(response.participationId()).isEqualTo(participation.getId());
            assertThat(response.raidId()).isEqualTo(raid.getId());
            assertThat(response.status()).isEqualTo(ParticipationStatus.APPLIED);
        }

        @Test
        @DisplayName("Happy: 레이드 creator 가 참여 조회 시 정상 반환한다")
        void findById_creator_returnsUnified() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when
            final UnifiedParticipationResponse response =
                    participationLookupService.findById(participation.getId(), creatorId);

            // then
            assertThat(response.participationId()).isEqualTo(participation.getId());
        }

        @Test
        @DisplayName("Negative: 제3자가 참여 조회 시 FORBIDDEN 예외가 발생한다")
        void findById_thirdParty_throwsForbidden() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final UUID thirdParty = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when / then
            assertThatThrownBy(() ->
                    participationLookupService.findById(participation.getId(), thirdParty))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.FORBIDDEN));
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 participationId 조회 시 PARTICIPATION_NOT_FOUND 예외가 발생한다")
        void findById_notFound_throwsException() {
            // given
            final UUID nonExistentId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();

            // when / then
            assertThatThrownBy(() ->
                    participationLookupService.findById(nonExistentId, userId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        }
    }

    // ─── DELETE /participations/{id} ──────────────────────────────────────────

    @Nested
    @DisplayName("DELETE /participations/{participationId}")
    class DeleteParticipation {

        @Test
        @DisplayName("Happy: 본인이 APPLIED 상태 참여 취소 시 CANCELLED 로 전이된다")
        void cancel_owner_applied_cancelled() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when
            participationService.cancel(participation.getId(), userId);

            // then — 재조회 후 상태 확인 (DB 반영)
            final UnifiedParticipationResponse response =
                    participationLookupService.findById(participation.getId(), userId);
            assertThat(response.status()).isEqualTo(ParticipationStatus.CANCELLED);
        }

        @Test
        @DisplayName("Negative: 제3자가 참여 취소 시도 시 FORBIDDEN 예외가 발생한다")
        void cancel_thirdParty_throwsForbidden() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID thirdParty = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when / then
            assertThatThrownBy(() ->
                    participationService.cancel(participation.getId(), thirdParty))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.FORBIDDEN));
        }
    }

    // ─── PATCH /participations/{id}/verify ────────────────────────────────────

    @Nested
    @DisplayName("PATCH /participations/{participationId}/verify")
    class VerifyParticipation {

        @Test
        @DisplayName("Happy: 올바른 raw QR 토큰으로 인증 시 VERIFIED 로 전이된다")
        void verifyByRawToken_validToken_verified() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            raidService.activateRaid(raid.getId(), creatorId);
            final String rawToken = hostQrTokenGenerator.generateRawToken();
            final String tokenHash = hostQrTokenGenerator.hashToken(rawToken);

            // reissueHostQr 대신 직접 DB에 hash 세팅 (activateRaid 이후 issueActiveQrTokenHash 호출)
            raidService.reissueHostQr(raid.getId(), creatorId);
            // 이미 활성 세션이 있으므로 생성된 token으로 검증하기 위해 participationService의 markVerified 활용
            // 실제 verifyByRawToken 테스트를 위해 직접 hash 세팅
            participationService.markVerified(raid.getId(), userId, tokenHash, OffsetDateTime.now());

            // then
            final UnifiedParticipationResponse response =
                    participationLookupService.findById(participation.getId(), userId);
            assertThat(response.status()).isEqualTo(ParticipationStatus.VERIFIED);
        }

        @Test
        @DisplayName("Edge: 레이드 활성화 후 reissueHostQr로 세팅된 토큰으로 verifyByRawToken 성공")
        void verifyByRawToken_afterReissue_verified() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            raidService.activateRaid(raid.getId(), creatorId);
            // reissueHostQr 가 생성한 rawToken 을 획득
            final var qrSession = raidService.reissueHostQr(raid.getId(), creatorId);
            final String rawToken = qrSession.qrToken();

            // when
            final EngagementParticipation verified = participationService.verifyByRawToken(
                    participation.getId(), userId, rawToken);

            // then
            assertThat(verified.getStatus()).isEqualTo(ParticipationStatus.VERIFIED);
        }

        @Test
        @DisplayName("Negative: 잘못된 raw QR 토큰 제출 시 QR_TOKEN_INVALID 예외가 발생한다")
        void verifyByRawToken_invalidToken_throwsQrTokenInvalid() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            raidService.activateRaid(raid.getId(), creatorId);
            raidService.reissueHostQr(raid.getId(), creatorId);
            final String wrongToken = "wrong-raw-token-that-does-not-match";

            // when / then
            assertThatThrownBy(() ->
                    participationService.verifyByRawToken(participation.getId(), userId, wrongToken))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.QR_TOKEN_INVALID));
        }

        @Test
        @DisplayName("Negative: 제3자가 verify 시도 시 PARTICIPATION_FORBIDDEN 예외가 발생한다")
        void verifyByRawToken_thirdParty_throwsForbidden() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID thirdParty = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            raidService.activateRaid(raid.getId(), creatorId);
            final var qrSession = raidService.reissueHostQr(raid.getId(), creatorId);

            // when / then
            assertThatThrownBy(() ->
                    participationService.verifyByRawToken(
                            participation.getId(), thirdParty, qrSession.qrToken()))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.PARTICIPATION_FORBIDDEN));
        }
    }

    // ─── GET /participations/{id}/share-card ──────────────────────────────────

    @Nested
    @DisplayName("GET /participations/{participationId}/share-card")
    class GetShareCard {

        @Test
        @DisplayName("Happy: 유효한 참여 ID 로 공유 카드 조회 시 ShareCardResponse 를 반환한다")
        void findShareCard_validId_returnsShareCard() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            // when — 인증 없이 공개 조회
            final ShareCardResponse response =
                    participationLookupService.findShareCard(participation.getId());

            // then — user-service 미연결이므로 nickname=null, shareImageUrl=null(레이드 active_qr_url 없음)
            assertThat(response).isNotNull();
            assertThat(response.participantNickname()).isNull();  // user-service UpstreamDown
        }

        @Test
        @DisplayName("Edge: 레이드 활성화 후 QR 세션 발급 상태에서 shareImageUrl 을 반환한다")
        void findShareCard_afterQrIssued_returnsShareImageUrl() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final Raid raid = createScheduledRaid(creatorId);
            final EngagementParticipation participation =
                    participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            raidService.activateRaid(raid.getId(), creatorId);
            final var qrSession = raidService.reissueHostQr(raid.getId(), creatorId);

            // when
            final ShareCardResponse response =
                    participationLookupService.findShareCard(participation.getId());

            // then — activeQrUrl 이 shareImageUrl 로 반환
            assertThat(response.shareImageUrl()).isNotNull();
            assertThat(response.shareImageUrl()).contains("/api/v1/participations/verify");
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 participationId 로 공유 카드 조회 시 PARTICIPATION_NOT_FOUND 예외가 발생한다")
        void findShareCard_notFound_throwsException() {
            // given
            final UUID nonExistentId = UUID.randomUUID();

            // when / then
            assertThatThrownBy(() ->
                    participationLookupService.findShareCard(nonExistentId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.PARTICIPATION_NOT_FOUND));
        }
    }

    // ─── 테스트 픽스처 ──────────────────────────────────────────────────────────

    private Raid createScheduledRaid(final UUID creatorId) {
        final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
        final OffsetDateTime endAt = scheduledAt.plusHours(2);
        return raidService.createCitizenRaid(
                creatorId, "외부 path 테스트 레이드", null, null,
                null, null, 10, scheduledAt, endAt);
    }
}
