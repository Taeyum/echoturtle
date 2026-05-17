package kr.echoturtle.user.application;

import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.user.domain.NicknamePolicy;
import kr.echoturtle.user.domain.NicknamePolicy.ValidationResult;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 닉네임 사용 가능 여부를 판단하는 유스케이스를 처리한다.
 *
 * <p>처리 순서:
 * <ol>
 *   <li>{@link NicknamePolicy#normalize(String)}로 앞뒤 공백을 제거한다.</li>
 *   <li>{@link NicknamePolicy#validateFormat(String)}으로 형식을 검증한다. 형식 위반이면 {@code false}를 반환한다.</li>
 *   <li>{@link UserRepository#existsByNicknameAndIdNot(String, UUID)}로 자기 자신을 제외한 중복을 확인한다.</li>
 * </ol>
 * </p>
 *
 * @since 2026-05-17
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NicknameAvailabilityService {

    private final NicknamePolicy nicknamePolicy;
    private final UserRepository userRepository;

    /**
     * 닉네임이 현재 로그인 사용자에게 사용 가능한지 확인한다.
     *
     * <p>자기 자신이 현재 사용 중인 닉네임은 사용 가능({@code true})으로 판단한다.
     * 형식 위반이거나 다른 사용자가 이미 사용 중이면 {@code false}를 반환한다.</p>
     *
     * @param userId      현재 로그인 사용자 ID (자기 자신 제외 기준)
     * @param rawNickname 검사할 닉네임 (앞뒤 공백 허용 — 내부에서 normalize 처리)
     * @return 사용 가능하면 {@code true}, 형식 위반이거나 중복이면 {@code false}
     */
    public boolean isAvailable(final UUID userId, final String rawNickname) {
        Objects.requireNonNull(userId, "userId must not be null");

        final String normalized = this.nicknamePolicy.normalize(rawNickname);

        return switch (this.nicknamePolicy.validateFormat(normalized)) {
            case ValidationResult.Failure ignored -> false;
            case ValidationResult.Success success ->
                !this.userRepository.existsByNicknameAndIdNot(
                        success.normalizedNickname(), userId);
        };
    }
}
