package kr.echoturtle.user.application;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.api.dto.UserSearchResponse;
import kr.echoturtle.user.application.dto.UserAdminDetailResponse;
import kr.echoturtle.user.application.dto.UserAdminListResponse;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 전용 사용자 조회(Query) 유스케이스를 처리한다.
 *
 * <p>클래스 레벨 {@code @Transactional(readOnly = true)}로 선언하여
 * 모든 메서드가 읽기 전용 트랜잭션에서 실행된다.</p>
 *
 * <p>sort 화이트리스트({@code createdAt}, {@code nickname}, {@code email})를 강제하여
 * JPQL injection 및 의도치 않은 필드 정렬을 방지한다.</p>
 *
 * @since 2026-05-18
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserAdminQueryService {

    /** 허용된 sort 필드 집합. 이 외의 값은 {@link IllegalArgumentException}을 발생시킨다. */
    static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of("createdAt", "nickname", "email");

    /** 최대 허용 페이지 크기. 초과 요청은 max 값으로 clamp 된다. */
    static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;

    /**
     * 관리자 전용 사용자 목록을 페이지로 조회한다.
     *
     * <p>sort 필드는 화이트리스트({@code createdAt}, {@code nickname}, {@code email})만 허용한다.
     * 허용되지 않은 필드가 포함되면 {@link IllegalArgumentException}을 던진다.
     * size가 {@code MAX_PAGE_SIZE}를 초과하면 {@code MAX_PAGE_SIZE}로 clamp 된다.
     * search가 비어있지 않으면 nickname/email LIKE 검색을 수행한다.</p>
     *
     * @param pageable 페이징 및 정렬 정보 (size 초과분은 clamp)
     * @param search   닉네임 또는 이메일 검색어 (null 또는 공백이면 전체 조회)
     * @return 사용자 목록 페이지 응답 DTO
     * @throws BusinessException 허용되지 않은 sort 필드를 요청한 경우 ({@link UserErrorCode#INVALID_SORT_FIELD})
     */
    public UserAdminListResponse listUsers(Pageable pageable, String search) {
        Objects.requireNonNull(pageable, "pageable must not be null");
        validateSortProperties(pageable.getSort());

        Pageable effective = clampSize(pageable);
        Page<User> page = (search != null && !search.isBlank())
            ? this.userRepository.findByNicknameOrEmailContaining(search.trim(), effective)
            : this.userRepository.findAll(effective);

        List<UserAdminListResponse.Entry> entries = page.getContent().stream()
            .map(this::toEntry)
            .toList();

        return new UserAdminListResponse(
            entries,
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages()
        );
    }

    /**
     * 이메일로 REGISTERED 활성 사용자를 단건 검색한다.
     *
     * <p>이메일은 대소문자를 구분하지 않고 조회하며, GUEST 또는 익명화된 사용자는 결과에서 제외한다.
     * {@code availableRoles} 는 현재 역할을 제외한 {@link UserRole} 전체 목록으로 계산한다.</p>
     *
     * @param email 검색할 이메일 (null 금지)
     * @return 이메일에 해당하는 사용자 역할 정보
     * @throws BusinessException REGISTERED 활성 사용자가 없으면 ({@link UserErrorCode#USER_NOT_FOUND})
     * @since 2026-05-19
     */
    public UserSearchResponse searchByEmail(final String email) {
        Objects.requireNonNull(email, "email must not be null");
        final String normalizedEmail = email.trim();

        final User user = this.userRepository.findRegisteredByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        final List<String> availableRoles = Arrays.stream(UserRole.values())
                .filter(role -> role != user.getRole())
                .map(UserRole::name)
                .toList();

        return new UserSearchResponse(
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                availableRoles
        );
    }

    /**
     * 관리자 전용 사용자 상세 정보를 조회한다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 상세 응답 DTO
     * @throws BusinessException 사용자를 찾을 수 없는 경우 ({@link UserErrorCode#USER_NOT_FOUND})
     */
    public UserAdminDetailResponse getUser(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = this.userRepository.findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        return toDetailResponse(user);
    }

    private void validateSortProperties(Sort sort) {
        sort.stream()
            .map(Sort.Order::getProperty)
            .filter(property -> !ALLOWED_SORT_PROPERTIES.contains(property))
            .findFirst()
            .ifPresent(invalid -> {
                throw new BusinessException(UserErrorCode.INVALID_SORT_FIELD);
            });
    }

    private Pageable clampSize(Pageable pageable) {
        if (pageable.getPageSize() <= MAX_PAGE_SIZE) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
    }

    private UserAdminListResponse.Entry toEntry(User user) {
        return new UserAdminListResponse.Entry(
            user.getId(),
            user.getEmail(),
            user.getNickname(),
            user.getRole() != null ? user.getRole().name() : null,
            user.getAccountState().name(),
            user.getCreatedAt()
        );
    }

    private UserAdminDetailResponse toDetailResponse(User user) {
        OffsetDateTime lastLoginAt = user.getLastActiveAt() != null
            ? OffsetDateTime.ofInstant(user.getLastActiveAt(), ZoneOffset.UTC)
            : null;
        return new UserAdminDetailResponse(
            user.getId(),
            user.getEmail(),
            user.getNickname(),
            user.getRole() != null ? user.getRole().name() : null,
            user.getAccountState().name(),
            user.getCreatedAt(),
            user.getUpdatedAt(),
            lastLoginAt
        );
    }
}
