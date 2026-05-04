# Participation HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [apply.http](apply.http) | 생성/신청 | `POST /api/v1/raids/{raidId}/participations` USER/guest 참여 신청 |
| [read.http](read.http) | 조회 | 참여 상세, QR 공유 카드, 내 참여 이력 |
| [verify.http](verify.http) | QR 검증 | `PATCH /api/v1/participations/{participationId}/verify` |
| [cancel.http](cancel.http) | 취소 | `DELETE /api/v1/participations/{participationId}` |

## Notes

- `POST /api/v1/participations/reservations`, `POST /api/v1/participations/walk-ins`, `POST /api/v1/participations/{id}/qr-verifications`는 현재 백엔드 매핑에 없어서 제거했다.
- guest 참여 신청은 `GUEST_SESSION` cookie가 필요하다.
- QR 공유 카드만 공개 요청이고, 나머지는 인증이 필요하다.
