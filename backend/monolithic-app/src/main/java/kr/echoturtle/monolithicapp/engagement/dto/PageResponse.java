package kr.echoturtle.monolithicapp.engagement.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * v3 spec 표준 페이지네이션 응답 래퍼.
 *
 * <p>Spring Data {@link Page}를 {@code content + page{number, size, totalElements, totalPages}} 포맷으로 변환한다.</p>
 * <p>향후 {@code common} 패키지로 승격 가능하나 초기에는 engagement 내부에 유지한다.</p>
 *
 * @param <T>     응답 항목 타입
 * @param content 항목 목록
 * @param page    페이지 메타 정보
 * @since 2026-04-23
 */
public record PageResponse<T>(List<T> content, PageMeta page) {

    /**
     * Spring Data {@link Page}를 응답 DTO로 변환한다.
     *
     * @param <E>    엔티티 타입
     * @param <T>    응답 항목 타입
     * @param page   Spring Data 페이지
     * @param mapper 엔티티 → 응답 항목 변환 함수
     * @return 페이지 응답 DTO
     * @since 2026-04-23
     */
    public static <E, T> PageResponse<T> of(final Page<E> page, final Function<E, T> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                new PageMeta(
                        page.getNumber(),
                        page.getSize(),
                        page.getTotalElements(),
                        page.getTotalPages()
                )
        );
    }

    /**
     * 페이지 메타 정보.
     *
     * @param number        현재 페이지 번호 (0-based)
     * @param size          페이지 크기
     * @param totalElements 전체 항목 수
     * @param totalPages    전체 페이지 수
     * @since 2026-04-23
     */
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
    }
}
