package kr.echoturtle.user.application;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserOAuthLink;
import kr.echoturtle.user.infrastructure.persistence.UserOAuthLinkRepository;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User 도메인 읽기(Query) 유스케이스를 처리한다.
 *
 * <p>클래스 레벨 {@code @Transactional(readOnly = true)}로 선언하여
 * 모든 메서드가 읽기 전용 트랜잭션에서 실행된다.</p>
 *
 * @since 2026-05-10
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserQueryService {

    private final UserRepository userRepository;
    private final UserOAuthLinkRepository oAuthLinkRepository;

    /**
     * 사용자 ID로 사용자를 조회한다.
     *
     * @param userId 사용자 ID
     * @return 조회된 {@link User}
     * @throws BusinessException 사용자를 찾을 수 없는 경우 ({@link UserErrorCode#USER_NOT_FOUND})
     */
    public User findById(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.userRepository.findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    }

    /**
     * 전체 사용자 목록을 페이지로 조회한다 (관리자 전용).
     *
     * @param pageable 페이징 정보
     * @return 사용자 페이지
     */
    public Page<User> findAll(Pageable pageable) {
        return this.userRepository.findAllOrderByCreatedAtDesc(pageable);
    }

    /**
     * 사용자의 OAuth 연결 목록을 조회한다.
     *
     * @param userId 사용자 ID
     * @return OAuth 연결 목록 (비어있으면 빈 목록)
     */
    public List<UserOAuthLink> findOAuthLinks(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.oAuthLinkRepository.findAllByUserId(userId);
    }

    /**
     * auth-service 내부 호출용 사용자 스냅샷을 조회한다.
     *
     * <p>JWT 갱신 시 role/accountState의 신뢰 출처(SoT)를 user-service DB에서 제공한다.
     * 익명화된 계정({@code anonymizedAt != null})은 정책상 사용 불가로 간주하여
     * {@link UserErrorCode#USER_NOT_FOUND}를 던진다.</p>
     *
     * @param userId 사용자 ID
     * @return 스냅샷 DTO
     * @throws BusinessException 사용자를 찾을 수 없거나 익명화된 경우 ({@link UserErrorCode#USER_NOT_FOUND})
     */
    public UserSnapshot getSnapshot(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = this.userRepository.findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        if (user.getAnonymizedAt() != null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return UserSnapshot.from(user);
    }
}
