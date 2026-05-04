# Raid HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [read.http](read.http) | 조회 | 공식/시민 레이드 목록, 내 레이드, 레이드 상세, 홈 카드 |
| [command.http](command.http) | 생성/수정/취소/완료 | 시민 레이드 생성, 수정, 취소 요청, 완료 처리 |
| [record.http](record.http) | 기록 | 공식/시민 레이드 기록, 시민 레이드 기록 상세 |

## 인증

- 공개 조회는 토큰 없이 실행할 수 있습니다.
- `내 레이드`, 생성, 수정, 취소, 완료 요청은 [../auth/auth-test.local.http](../auth/auth-test.local.http)에서 JWT를 먼저 발급해야 합니다.
- 401 검증은 `read.http`의 `내 레이드 목록 조회 - 토큰 없음` 요청처럼 `Authorization` 헤더가 없는 요청을 실행해야 합니다. `{{accessToken}}`이 있는 요청은 변수가 없으면 IntelliJ가 요청을 보내기 전에 실패합니다.
- 바로 시작 테스트는 [command.http](command.http)의 `시민 레이드 생성` 요청을 먼저 실행한 뒤, 이어서 `방금 생성한 시민 레이드 즉시 활성화` 요청을 실행합니다. 생성 요청은 `scheduledAt`을 현재 시각 기준 5분 뒤로 자동 계산하므로 활성화 가능 범위인 시작 30분 전 조건을 만족합니다.
- 쓰기 요청은 `Origin: {{origin}}`을 포함합니다.
