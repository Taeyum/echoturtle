package kr.echoturtle.user.application;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.application.dto.UserAdminDetailResponse;
import kr.echoturtle.user.application.dto.UserAdminListResponse;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserAdminQueryService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.
 * sort 화이트리스트 검증, size clamp, 검색 분기, 상세 조회를 다룬다.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserAdminQueryService 유닛 테스트")
class UserAdminQueryServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserAdminQueryService sut;

    @BeforeEach
    void setUp() {
        this.sut = new UserAdminQueryService(this.userRepository);
    }

    // ─── 공통 픽스처 ────────────────────────────────────────────────────────────

    private User makeRegisteredUser() {
        UUID id = UUID.randomUUID();
        User user = User.newRegistered(id, "user@example.com", "테스트유저");
        return user;
    }

    private Page<User> pageOf(User... users) {
        return new PageImpl<>(List.of(users));
    }

    // ─── listUsers ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("listUsers() — 목록 조회")
    class ListUsers {

        @Test
        @DisplayName("Happy: 검색어 없으면 findAll 호출 후 응답 DTO를 반환한다")
        void happy_검색어없음_findAll호출() {
            // given
            User user = makeRegisteredUser();
            PageRequest pageable = PageRequest.of(0, 20, Sort.by("createdAt").descending());
            when(userRepository.findAll(pageable)).thenReturn(pageOf(user));

            // when
            UserAdminListResponse result = sut.listUsers(pageable, null);

            // then
            assertThat(result.entries()).hasSize(1);
            assertThat(result.entries().get(0).email()).isEqualTo("user@example.com");
            assertThat(result.totalElements()).isEqualTo(1L);
            verify(userRepository).findAll(pageable);
        }

        @Test
        @DisplayName("Happy: 검색어 있으면 findByNicknameOrEmailContaining 호출 후 응답 DTO를 반환한다")
        void happy_검색어있음_searchQuery호출() {
            // given
            User user = makeRegisteredUser();
            PageRequest pageable = PageRequest.of(0, 20, Sort.by("createdAt").descending());
            when(userRepository.findByNicknameOrEmailContaining(eq("테스트"), any()))
                .thenReturn(pageOf(user));

            // when
            UserAdminListResponse result = sut.listUsers(pageable, "테스트");

            // then
            assertThat(result.entries()).hasSize(1);
            verify(userRepository).findByNicknameOrEmailContaining(eq("테스트"), any());
        }

        @Test
        @DisplayName("Happy: 결과가 없으면 빈 entries와 totalElements=0을 반환한다")
        void happy_결과없음_빈응답반환() {
            // given
            PageRequest pageable = PageRequest.of(0, 20, Sort.by("createdAt").descending());
            when(userRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of()));

            // when
            UserAdminListResponse result = sut.listUsers(pageable, null);

            // then
            assertThat(result.entries()).isEmpty();
            assertThat(result.totalElements()).isZero();
        }

        @Test
        @DisplayName("Edge: size가 MAX_PAGE_SIZE(100)를 초과하면 100으로 clamp 된 Pageable로 조회한다")
        void edge_size초과_clamp() {
            // given
            PageRequest largePage = PageRequest.of(0, 200, Sort.by("createdAt").descending());
            when(userRepository.findAll(any(PageRequest.class))).thenReturn(Page.empty());

            // when
            sut.listUsers(largePage, null);

            // then — clamp 된 size=100 으로 호출되어야 한다
            verify(userRepository).findAll(PageRequest.of(0, 100, Sort.by("createdAt").descending()));
        }

        @Test
        @DisplayName("Edge: size가 MAX_PAGE_SIZE(100) 이하이면 clamp 없이 그대로 조회한다")
        void edge_size이하_clamp없음() {
            // given
            PageRequest pageable = PageRequest.of(0, 50, Sort.by("createdAt").descending());
            when(userRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of()));

            // when
            sut.listUsers(pageable, null);

            // then — 원래 pageable 그대로 전달
            verify(userRepository).findAll(pageable);
        }

        @Test
        @DisplayName("Edge: 검색어가 공백만이면 null로 간주하여 findAll 호출한다")
        void edge_검색어공백_findAll호출() {
            // given
            PageRequest pageable = PageRequest.of(0, 20, Sort.by("createdAt").descending());
            when(userRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of()));

            // when
            sut.listUsers(pageable, "   ");

            // then
            verify(userRepository).findAll(pageable);
        }

        @Test
        @DisplayName("Negative: 허용되지 않은 sort 필드 → INVALID_SORT_FIELD BusinessException을 던진다")
        void negative_허용되지않은sort_예외() {
            // given
            PageRequest badSort = PageRequest.of(0, 20, Sort.by("invalidField").descending());

            // when / then
            assertThatThrownBy(() -> sut.listUsers(badSort, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.INVALID_SORT_FIELD));
        }

        @Test
        @DisplayName("Negative: pageable이 null이면 NullPointerException을 던진다")
        void negative_null_pageable_예외() {
            assertThatThrownBy(() -> sut.listUsers(null, null))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: 허용된 sort 필드 중 하나라도 허용되지 않은 것이 섞이면 예외를 던진다")
        void negative_혼합sort_예외() {
            // given — createdAt 은 허용, badField 는 불허
            Sort mixed = Sort.by(
                Sort.Order.desc("createdAt"),
                Sort.Order.asc("badField")
            );
            PageRequest mixedPage = PageRequest.of(0, 20, mixed);

            // when / then
            assertThatThrownBy(() -> sut.listUsers(mixedPage, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.INVALID_SORT_FIELD));
        }
    }

    // ─── getUser ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("getUser() — 단건 상세 조회")
    class GetUser {

        @Test
        @DisplayName("Happy: 존재하는 userId → 상세 응답 DTO를 반환한다")
        void happy_존재하는userId_상세응답반환() {
            // given
            User user = makeRegisteredUser();
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            // when
            UserAdminDetailResponse result = sut.getUser(user.getId());

            // then
            assertThat(result.userId()).isEqualTo(user.getId());
            assertThat(result.email()).isEqualTo("user@example.com");
            assertThat(result.nickname()).isEqualTo("테스트유저");
            assertThat(result.role()).isEqualTo("USER");
            assertThat(result.status()).isEqualTo("REGISTERED");
        }

        @Test
        @DisplayName("Happy: lastLoginAt 필드가 User.lastActiveAt으로 변환되어 반환된다")
        void happy_lastLoginAt_올바른변환() {
            // given
            User user = makeRegisteredUser();
            user.touch();
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            // when
            UserAdminDetailResponse result = sut.getUser(user.getId());

            // then
            assertThat(result.lastLoginAt()).isNotNull();
            OffsetDateTime expected = OffsetDateTime.ofInstant(user.getLastActiveAt(), ZoneOffset.UTC);
            assertThat(result.lastLoginAt()).isEqualToIgnoringNanos(expected);
        }

        @Test
        @DisplayName("Edge: role이 null인 GUEST 사용자 조회 시 role 필드가 null이다")
        void edge_guest사용자_role_null() {
            // given
            UUID id = UUID.randomUUID();
            User guest = User.newGuest(id, id);
            when(userRepository.findById(id)).thenReturn(Optional.of(guest));

            // when
            UserAdminDetailResponse result = sut.getUser(id);

            // then
            assertThat(result.role()).isNull();
            assertThat(result.status()).isEqualTo("GUEST");
        }

        @Test
        @DisplayName("Edge: 익명화된 사용자 조회 시 email/nickname이 null로 반환된다")
        void edge_익명화사용자_null필드반환() {
            // given
            User user = makeRegisteredUser();
            user.anonymize();
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            // when
            UserAdminDetailResponse result = sut.getUser(user.getId());

            // then
            assertThat(result.email()).isNull();
            assertThat(result.nickname()).isNull();
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 userId → USER_NOT_FOUND BusinessException을 던진다")
        void negative_존재하지않는userId_예외() {
            // given
            UUID unknownId = UUID.randomUUID();
            when(userRepository.findById(unknownId)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.getUser(unknownId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: userId가 null이면 NullPointerException을 던진다")
        void negative_null_userId_예외() {
            assertThatThrownBy(() -> sut.getUser(null))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
