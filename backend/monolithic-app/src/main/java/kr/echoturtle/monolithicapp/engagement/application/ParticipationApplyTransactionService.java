package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ParticipationApplyTransactionService {

    private final ParticipationRepository participationRepository;
    private final RaidRepository raidRepository;
    private final UuidV7Generator uuidV7Generator;

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 30)
    public ParticipationApplyResult applyInTransaction(
            final UUID raidId,
            final UUID userId,
            final ActorState snapshot,
            final OffsetDateTime now) {
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        if (raid.isExpiredAt(now)) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        }
        if (raid.getStatus() != RaidStatus.SCHEDULED && raid.getStatus() != RaidStatus.ACTIVE) {
            throw new BusinessException(EngagementErrorCode.RAID_NOT_OPEN);
        }

        final Participation existingParticipation = this.participationRepository
                .findByRaidIdAndUserId(raidId, userId)
                .orElse(null);
        if (existingParticipation != null) {
            return handleExistingParticipation(existingParticipation);
        }

        final long current = this.participationRepository.countByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED, ParticipationStatus.COMPLETED));
        if (current >= raid.getCapacity()) {
            throw new BusinessException(EngagementErrorCode.CAPACITY_EXCEEDED);
        }

        final Participation newParticipation = Participation.builder()
                .id(this.uuidV7Generator.next())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(snapshot)
                .build();
        try {
            return new ParticipationApplyResult(this.participationRepository.saveAndFlush(newParticipation), true);
        } catch (DataIntegrityViolationException e) {
            final Participation duplicatedParticipation = this.participationRepository
                    .findByRaidIdAndUserId(raidId, userId)
                    .orElseThrow(() -> new BusinessException(EngagementErrorCode.DUPLICATE_PARTICIPATION, e));
            return new ParticipationApplyResult(duplicatedParticipation, false);
        }
    }

    private ParticipationApplyResult handleExistingParticipation(final Participation participation) {
        if (participation.getStatus() == ParticipationStatus.CANCELLED) {
            participation.reapply();
            return new ParticipationApplyResult(participation, false);
        }
        if (participation.getStatus() == ParticipationStatus.COMPLETED) {
            throw new BusinessException(EngagementErrorCode.PARTICIPATION_ALREADY_COMPLETED_FOR_REAPPLY);
        }
        return new ParticipationApplyResult(participation, false);
    }
}
