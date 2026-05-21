package kr.echoturtle.monolithicapp.notification.integration._support;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.application.QrTokenHasher;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 통합 테스트 공통 fixture 컴포넌트.
 *
 * <p>검증된 참여자와 활성 레이드를 생성하는 헬퍼 메서드를 제공한다.
 * proxy self-invocation 문제를 피하기 위해 내부 생성 로직을 private 메서드로 분리하고,
 * {@link TransactionTemplate}으로 트랜잭션을 명시 관리한다.</p>
 *
 * @since 2026-04-28
 */
@Component
public class NotificationIntegrationFixtures {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RaidRepository raidRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private QrTokenHasher qrTokenHasher;

    /**
     * 검증된 REGISTERED 참여자와 ACTIVE 레이드 세트를 생성하고 반환한다.
     *
     * <p>생성된 모든 엔티티는 독립 트랜잭션으로 commit된다.
     * 테스트 시나리오에서 별도 트랜잭션을 열어 알림 생성 등을 검증할 수 있다.</p>
     *
     * @return 레이드·참여자 fixture 레코드
     * @since 2026-04-28
     */
    public RaidWithParticipantFixture createActiveRaidWithVerifiedRegisteredParticipant() {
        return this.transactionTemplate.execute(status -> this.createActiveRaidInternal());
    }

    public RaidWithParticipantFixture createSchedulableRaidWithVerifiedRegisteredParticipant() {
        return this.transactionTemplate.execute(status -> this.createSchedulableRaidInternal());
    }

    public RaidWithParticipantFixture createCancellableScheduledRaidWithVerifiedRegisteredParticipant() {
        return this.transactionTemplate.execute(status -> this.createCancellableScheduledRaidInternal());
    }

    public RaidWithParticipantFixture createActiveRaidWithAppliedRegisteredParticipant() {
        return this.transactionTemplate.execute(status -> this.createActiveRaidWithAppliedParticipantInternal());
    }

    public RaidWithParticipantFixture createScheduledRaidWithAppliedRegisteredParticipant(final OffsetDateTime scheduledAt) {
        return this.transactionTemplate.execute(status -> this.createScheduledRaidWithAppliedParticipantInternal(scheduledAt));
    }

    /**
     * 단독 검증 참여자를 기존 레이드에 추가하여 반환한다.
     *
     * @param raidId    참여 대상 레이드 ID
     * @param managerId 레이드 관리자 ID (연관 사용자)
     * @return 레이드·참여자 fixture 레코드
     * @since 2026-04-28
     */
    public RaidWithParticipantFixture createVerifiedRegisteredParticipation(final UUID raidId, final UUID managerId) {
        return this.transactionTemplate.execute(status -> {
            final UUID participantUserId = this.uuidV7Generator.next();
            this.userRepository.save(User.newRegistered(
                    participantUserId,
                    "participant-" + participantUserId + "@test.local",
                    "참여자-" + participantUserId
            ));

            final Participation participation = Participation.builder()
                    .id(this.uuidV7Generator.next())
                    .raidId(raidId)
                    .userId(participantUserId)
                    .actorStateAtCreation(ActorState.REGISTERED)
                    .build();
            participation.markVerified("QR-" + participantUserId, OffsetDateTime.now());
            this.participationRepository.save(participation);

            return new RaidWithParticipantFixture(
                    raidId,
                    participantUserId,
                    managerId,
                    participation,
                    null
            );
        });
    }

    /**
     * 레이드 생성 + ACTIVE 전이 + 검증된 참여자 추가를 하나의 트랜잭션으로 처리한다.
     *
     * <p>proxy self-invocation 회피를 위해 {@link TransactionTemplate} 콜백 안에서 직접 호출한다.</p>
     *
     * @return 레이드·참여자 fixture 레코드
     * @since 2026-04-28
     */
    private RaidWithParticipantFixture createActiveRaidInternal() {
        final UUID managerId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                managerId,
                "manager-" + managerId + "@test.local",
                "관리자-" + managerId
        ));

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(managerId)
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .description("통합 테스트용 레이드")
                .locationName("테스트 장소")
                .locationLat(37.5)
                .locationLng(127.0)
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusHours(1))
                .build();
        raid.activate(OffsetDateTime.now());
        final String activeQrToken = "QR-ACTIVE-" + raid.getId();
        this.issueActiveQrToken(raid, activeQrToken);
        this.raidRepository.save(raid);

        final UUID participantUserId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                participantUserId,
                "participant-" + participantUserId + "@test.local",
                "참여자-" + participantUserId
        ));

        final Participation participation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raid.getId())
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        participation.markVerified("QR-" + participantUserId, OffsetDateTime.now());
        this.participationRepository.save(participation);

        return new RaidWithParticipantFixture(
                raid.getId(),
                participantUserId,
                managerId,
                participation,
                activeQrToken
        );
    }

    private RaidWithParticipantFixture createSchedulableRaidInternal() {
        final UUID managerId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                managerId,
                "manager-" + managerId + "@test.local",
                "manager-" + managerId
        ));

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(managerId)
                .status(RaidStatus.SCHEDULED)
                .title("Schedulable raid")
                .description("Fixture raid for start notification wiring")
                .locationName("Fixture location")
                .locationLat(37.5)
                .locationLng(127.0)
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        this.raidRepository.save(raid);

        final UUID participantUserId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                participantUserId,
                "participant-" + participantUserId + "@test.local",
                "participant-" + participantUserId
        ));

        final Participation participation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raid.getId())
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        participation.markVerified("QR-" + participantUserId, OffsetDateTime.now());
        this.participationRepository.save(participation);

        return new RaidWithParticipantFixture(
                raid.getId(),
                participantUserId,
                managerId,
                participation,
                null
        );
    }

    private RaidWithParticipantFixture createActiveRaidWithAppliedParticipantInternal() {
        final UUID managerId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                managerId,
                "manager-" + managerId + "@test.local",
                "manager-" + managerId
        ));

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(managerId)
                .status(RaidStatus.SCHEDULED)
                .title("Active applied raid")
                .description("Fixture raid for participation approval wiring")
                .locationName("Fixture location")
                .locationLat(37.5)
                .locationLng(127.0)
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusHours(1))
                .build();
        raid.activate(OffsetDateTime.now());
        final String activeQrToken = "QR-ACTIVE-" + raid.getId();
        this.issueActiveQrToken(raid, activeQrToken);
        this.raidRepository.save(raid);

        final UUID participantUserId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                participantUserId,
                "participant-" + participantUserId + "@test.local",
                "participant-" + participantUserId
        ));

        final Participation participation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raid.getId())
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        this.participationRepository.save(participation);

        return new RaidWithParticipantFixture(
                raid.getId(),
                participantUserId,
                managerId,
                participation,
                activeQrToken
        );
    }

    private RaidWithParticipantFixture createScheduledRaidWithAppliedParticipantInternal(final OffsetDateTime scheduledAt) {
        final UUID managerId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                managerId,
                "manager-" + managerId + "@test.local",
                "manager-" + managerId
        ));

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(managerId)
                .status(RaidStatus.SCHEDULED)
                .title("Scheduled applied raid")
                .description("Fixture raid for start reminder wiring")
                .locationName("Fixture location")
                .locationLat(37.5)
                .locationLng(127.0)
                .capacity(30)
                .scheduledAt(scheduledAt)
                .build();
        this.raidRepository.save(raid);

        final UUID participantUserId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                participantUserId,
                "participant-" + participantUserId + "@test.local",
                "participant-" + participantUserId
        ));

        final Participation participation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raid.getId())
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        this.participationRepository.save(participation);

        return new RaidWithParticipantFixture(
                raid.getId(),
                participantUserId,
                managerId,
                participation,
                null
        );
    }

    /**
     * 레이드와 검증된 참여자 정보를 담는 fixture 레코드.
     *
     * @param raidId            레이드 ID
     * @param participantUserId 검증된 참여자 사용자 ID
     * @param managerId         레이드 관리자(생성자) ID
     * @param participation     참여 엔티티
     * @since 2026-04-28
     */
    private RaidWithParticipantFixture createCancellableScheduledRaidInternal() {
        final UUID managerId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                managerId,
                "manager-" + managerId + "@test.local",
                "manager-" + managerId
        ));

        final Raid raid = Raid.builder()
                .id(this.uuidV7Generator.next())
                .raidType(RaidType.OFFICIAL)
                .creatorId(managerId)
                .status(RaidStatus.SCHEDULED)
                .title("Cancellable scheduled raid")
                .description("Fixture raid for cancellation notification wiring")
                .locationName("Fixture location")
                .locationLat(37.5)
                .locationLng(127.0)
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusHours(5))
                .build();
        this.raidRepository.save(raid);

        final UUID participantUserId = this.uuidV7Generator.next();
        this.userRepository.save(User.newRegistered(
                participantUserId,
                "participant-" + participantUserId + "@test.local",
                "participant-" + participantUserId
        ));

        final Participation participation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raid.getId())
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        participation.markVerified("QR-" + participantUserId, OffsetDateTime.now());
        this.participationRepository.save(participation);

        return new RaidWithParticipantFixture(
                raid.getId(),
                participantUserId,
                managerId,
                participation,
                null
        );
    }

    public record RaidWithParticipantFixture(
            UUID raidId,
            UUID participantUserId,
            UUID managerId,
            Participation participation,
            String activeQrToken
    ) {}

    private void issueActiveQrToken(final Raid raid, final String rawToken) {
        final OffsetDateTime issuedAt = OffsetDateTime.now();
        raid.issueActiveQrTokenHash(
                this.qrTokenHasher.hash(rawToken),
                issuedAt,
                issuedAt.plusMinutes(30)
        );
    }
}
