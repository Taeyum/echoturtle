package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.api.dto.ProfileUpdateRequest;
import kr.echoturtle.user.api.dto.ProfileUpdateResponse;
import kr.echoturtle.user.domain.NicknamePolicy;
import kr.echoturtle.user.domain.NicknamePolicy.ValidationResult;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 프로필 수정 유스케이스를 처리한다.
 *
 * <p>닉네임 형식 검증({@link NicknamePolicy})과 중복 검사({@link UserRepository#existsByNicknameAndIdNot})를
 * 포함한 프로필 partial update를 단일 트랜잭션으로 수행한다.
 * 닉네임과 프로필 이미지 URL 모두 nullable — null 필드는 기존 값을 유지한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final NicknamePolicy nicknamePolicy;
    private final UuidV7Generator uuidV7Generator;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 현재 로그인 사용자의 프로필을 수정한다.
     *
     * <p>닉네임이 null이 아닌 경우:
     * <ol>
     *   <li>{@link NicknamePolicy#normalize(String)}로 앞뒤 공백을 제거한다.</li>
     *   <li>{@link NicknamePolicy#validateFormat(String)}으로 형식을 검증한다. 위반 시 {@link UserErrorCode#NICKNAME_INVALID_FORMAT}.</li>
     *   <li>자기 자신을 제외한 닉네임 중복을 확인한다. 중복 시 {@link UserErrorCode#NICKNAME_DUPLICATED}.</li>
     *   <li>{@link User#changeNickname(String)}으로 닉네임을 변경한다.</li>
     * </ol>
     * </p>
     *
     * <p>profileImageUrl이 null이 아닌 경우 {@link User#updateProfileImageUrl(String)}을 호출한다.</p>
     *
     * @param userId  현재 로그인 사용자 ID
     * @param request 프로필 수정 요청 (nickname/profileImageUrl nullable)
     * @return 수정 후 프로필 응답 DTO
     * @throws BusinessException 사용자를 찾을 수 없는 경우 ({@link UserErrorCode#USER_NOT_FOUND}),
     *                           닉네임 형식 위반 ({@link UserErrorCode#NICKNAME_INVALID_FORMAT}),
     *                           닉네임 중복 ({@link UserErrorCode#NICKNAME_DUPLICATED})
     */
    @Transactional
    public ProfileUpdateResponse updateMyProfile(final UUID userId, final ProfileUpdateRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        // 동시 수정 충돌 방지를 위해 Pessimistic Write Lock 사용
        final User user = this.userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        boolean changed = false;

        if (request.nickname() != null) {
            final String normalized = this.nicknamePolicy.normalize(request.nickname());
            switch (this.nicknamePolicy.validateFormat(normalized)) {
                case ValidationResult.Failure ignored ->
                    throw new BusinessException(UserErrorCode.NICKNAME_INVALID_FORMAT);
                case ValidationResult.Success success -> {
                    if (this.userRepository.existsByNicknameAndIdNot(success.normalizedNickname(), userId)) {
                        throw new BusinessException(UserErrorCode.NICKNAME_DUPLICATED);
                    }
                    user.changeNickname(success.normalizedNickname());
                }
            }
            changed = true;
        }

        if (request.profileImageUrl() != null) {
            user.updateProfileImageUrl(request.profileImageUrl());
            changed = true;
        }

        if (changed) {
            this.publishUserUpdatedEvent(user);
        }

        log.info("프로필 수정 완료: userId={}", userId);
        return ProfileUpdateResponse.from(user);
    }

    /**
     * Outbox 패턴으로 user.updated.v1 이벤트를 발행한다.
     *
     * <p>{@link UserCommandService#publishUserEvent} 와 동일한 contract — downstream 정합 보존.
     * 트랜잭션 안에서만 호출 (OutboxPublisher MANDATORY 전파).</p>
     */
    private void publishUserUpdatedEvent(final User user) {
        final UserCommandService.UserEventPayload payload = new UserCommandService.UserEventPayload(
            user.getId(),
            user.getAccountState().name(),
            user.getRole() != null ? user.getRole().name() : null,
            user.getNickname()
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
            this.uuidV7Generator.next().toString(),
            "/turtle/user-service",
            "user.updated.v1",
            OffsetDateTime.now(this.clock),
            payload
        );
        this.outboxPublisher.publish(
            "User",
            user.getId().toString(),
            envelope,
            user.getId().toString(),
            null,
            null
        );
    }
}
