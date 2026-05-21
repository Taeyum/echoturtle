# Raid HTTP Requests

## Files

| File | Purpose | Requests |
|---|---|---|
| [read.http](read.http) | 조회 | 공식/시민 레이드 목록, 내 레이드, 상세, 홈 active/idle, home composite v1/v2 |
| [command.http](command.http) | 명령 | 시민/공식 레이드 생성, 수정, 취소, 활성화, 완료, host QR 조회/재발급 |
| [record.http](record.http) | 기록 | 공식/시민 레이드 기록 목록, 시민 레이드 기록 상세 |

## Notes

- 공개 조회는 토큰 없이 실행할 수 있다.
- `GET /api/v1/raids/me`, 생성, 수정, 취소, 활성화, 완료, host QR 요청은 인증이 필요하다.
- `POST /api/v1/raids/official`은 `ADMIN` 또는 `SUPER_ADMIN` 권한이 필요하다.
- `command.http`의 생성 요청은 `scheduledAt`, `endAt`을 현재 시각 기준 미래 값으로 자동 설정한다.
