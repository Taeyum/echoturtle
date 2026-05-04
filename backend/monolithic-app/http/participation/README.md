# Participation HTTP Requests

## 파일

| 파일 | 구분 | 요청 |
|---|---|---|
| [apply.http](apply.http) | 생성/신청 | USER 참여 신청, 게스트 참여 신청, 예약 alias, 현장 참여 |
| [cancel.http](cancel.http) | 취소 | 참여 취소 |
| [verify.http](verify.http) | 인증/수정 | QR 인증, QR 인증 alias |
| [read.http](read.http) | 조회 | 참여 상세, QR 공유 카드, 내 참여 이력 |

## 인증

- 사용자 참여 요청은 `{{accessToken}}`을 사용합니다.
- 게스트 참여 요청은 `GUEST_SESSION` 쿠키를 사용합니다.
- 쓰기 요청은 `Origin: {{origin}}`을 포함합니다.
- 참여 상세 조회는 인증이 필요하고, QR 공유 카드만 공개 요청입니다.
