package kr.echoturtle.chatmedia.infrastructure.projection;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 업로더 프로필 resolver.
 *
 * <p>projection 을 batch 조회하고 miss 만 user-service 내부 API fallback 으로 보강한다.
 * 모든 조회가 실패한 사용자는 fallback nickname 으로 채운다.</p>
 *
 * @since 2026-05-13
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UploaderProfileResolver {

    private static final String FALLBACK_NICKNAME = "알 수 없음";

    private final UploaderProfileProjectionRepository projectionRepository;
    private final UserServiceInternalClient userServiceInternalClient;

    /**
     * 업로더 프로필을 batch 조회한다.
     *
     * @param uploaderIds 업로더 ID 목록
     * @return 사용자 ID별 프로필 snapshot
     * @since 2026-05-13
     */
    public Map<UUID, UploaderProfileSnapshot> resolveAll(final Collection<UUID> uploaderIds) {
        if (uploaderIds == null || uploaderIds.isEmpty()) {
            return Map.of();
        }

        final Map<UUID, UploaderProfileSnapshot> resolved = this.projectionRepository
                .findAllByUserIdIn(uploaderIds)
                .stream()
                .map(UploaderProfileProjection::toSnapshot)
                .collect(Collectors.toMap(UploaderProfileSnapshot::userId, Function.identity()));

        final var missing = uploaderIds.stream()
                .distinct()
                .filter(id -> !resolved.containsKey(id))
                .toList();

        if (!missing.isEmpty()) {
            try {
                this.userServiceInternalClient.findAllByIdIn(missing)
                        .forEach(snapshot -> resolved.put(snapshot.userId(), snapshot));
            } catch (final RuntimeException e) {
                log.warn("업로더 프로필 fallback 조회 실패 — missingCount={}", missing.size(), e);
            }
        }

        final Map<UUID, UploaderProfileSnapshot> result = new HashMap<>(resolved);
        uploaderIds.forEach(id -> result.computeIfAbsent(id, this::fallback));
        return result;
    }

    private UploaderProfileSnapshot fallback(final UUID userId) {
        return new UploaderProfileSnapshot(userId, FALLBACK_NICKNAME, null, 0L);
    }
}
