package kr.echoturtle.engagement.record.application;

import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.record.application.dto.RecordTrashPhotoCursorResponse;
import kr.echoturtle.engagement.record.application.dto.RecordTrashPhotoCursorResponse.TrashPhotoItem;
import kr.echoturtle.engagement.record.application.port.RecordTrashPhotoQueryPort;
import kr.echoturtle.engagement.record.application.port.RecordTrashPhotoQueryPort.RecordTrashPhotoPage;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 완료된 official 레이드의 종류별 사진 cursor pagination 응답을 조립하는 서비스.
 *
 * <p>raid 유효성 검증과 가시성 필터링은 {@link RaidRecordQueryService} 에 위임하고,
 * 사진 데이터 조회는 {@link RecordTrashPhotoQueryPort} 에 위임한다.</p>
 *
 * <p>JPA 트랜잭션 범위 최소화:
 * raid validation ({@link RaidRecordQueryService#findOfficialCompleted} — {@code readOnly} 트랜잭션)
 * 과 photo 조회 (port — HTTP or noop) 를 분리하여 트랜잭션 안에서 외부 호출을 수행하지 않는다.</p>
 *
 * <p>RAID_ONLY 가시성 항목 필터링 정책 — 응답 list 에서 항목 제거:
 * hasNext / nextCursor 는 port 의 결과를 그대로 유지하며,
 * filtering 후 페이지 내 항목 수가 줄어들 수 있다.</p>
 *
 * @since 2026-05-14
 */
@Service
@RequiredArgsConstructor
public class TrashPhotoQueryService {

    private final RaidRecordQueryService raidRecordQueryService;
    private final RecordTrashPhotoQueryPort trashPhotoQueryPort;
    private final RecordTrashPhotoMapper photoMapper;

    /**
     * 완료된 official 레이드의 종류별 사진 cursor pagination 응답을 조회한다.
     *
     * <p>raid 유효성 검증은 {@link RaidRecordQueryService#findOfficialCompleted} 의
     * {@code readOnly} 트랜잭션 안에서 수행된다.
     * 이후 photo page 조회 (port) 와 가시성 필터링은 트랜잭션 외부에서 수행된다.</p>
     *
     * @param raidId        레이드 ID
     * @param trashType     사진 쓰레기 종류
     * @param cursor        마지막 link ID (UUIDv7 String). null 이면 첫 페이지
     * @param size          페이지 크기 (1..50)
     * @param requesterId   요청자 사용자 ID (anonymous 이면 null)
     * @param requesterRole 요청자 역할 (anonymous 이면 null)
     * @return 종류별 사진 cursor pagination 응답
     * @throws kr.echoturtle.common.web.BusinessException 레이드 미존재 또는 official·COMPLETED 가 아닌 경우 (ENG_001)
     * @since 2026-05-14
     */
    public RecordTrashPhotoCursorResponse findTrashPhotos(
            final UUID raidId,
            final TrashReportType trashType,
            @Nullable final String cursor,
            final int size,
            @Nullable final UUID requesterId,
            @Nullable final String requesterRole
    ) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(trashType, "trashType must not be null");

        // JPA readOnly 트랜잭션: raid 유효성 검증 + 참여자 여부 판정
        final Raid raid = this.raidRecordQueryService.findOfficialCompleted(raidId);
        final boolean canReadRaidOnly = this.raidRecordQueryService.canReadRaidOnly(
                raid, requesterId, requesterRole);

        // 트랜잭션 외부: photo page 조회 (port — HTTP or noop)
        final RecordTrashPhotoPage page = this.trashPhotoQueryPort.query(raidId, trashType, cursor, size);

        final List<TrashPhotoItem> items = page.photos().stream()
                .filter(raw -> canReadRaidOnly || !RaidRecordQueryService.RAID_ONLY_VISIBILITY.equals(raw.visibility()))
                .map(raw -> this.photoMapper.toItem(raidId, raw))
                .toList();

        return new RecordTrashPhotoCursorResponse(
                raidId, trashType, items, page.nextCursor(), page.hasNext());
    }
}
