# Monolithic HTTP Requests

IntelliJ HTTP Client 기준 로컬 API 검증 파일 모음입니다.

## Common Flow

1. [auth/auth-test.local.http](auth/auth-test.local.http) 또는 [auth/auth-test.example.http](auth/auth-test.example.http)에서 테스트 JWT를 발급한다.
2. 일반 API는 `Authorization: Bearer {{accessToken}}`을 사용한다.
3. 권한 검증이 필요한 API는 `{{userAccessToken}}`, `{{superAdminAccessToken}}`을 구분해서 사용한다.
4. 쓰기 요청은 Fetch Metadata/CSRF 검증 때문에 `Origin: {{origin}}` 헤더를 포함한다.

## Folders

| Folder | Purpose | README |
|---|---|---|
| [common/](common/) | health, info, JWKS | [common/README.md](common/README.md) |
| [auth/](auth/) | OAuth, refresh, logout, test JWT | [auth/README.md](auth/README.md) |
| [admin/](admin/) | SUPER_ADMIN 사용자 관리 | [admin/README.md](admin/README.md) |
| [raid/](raid/) | 레이드 조회, 생성, 수정, 취소, 활성화, 완료, 기록 | [raid/README.md](raid/README.md) |
| [participation/](participation/) | 참여 신청, 조회, 취소, QR 검증 | [participation/README.md](participation/README.md) |
| [mypage/](mypage/) | 내 프로필, 알림 설정, 탈퇴 | [mypage/README.md](mypage/README.md) |
| [notification/](notification/) | 알림 inbox, 읽음 처리, 알림 설정 | [notification/README.md](notification/README.md) |
| [turtle/](turtle/) | 내 거북이, 활동 이력 | [turtle/README.md](turtle/README.md) |
| [badge/](badge/) | 뱃지 목록, 내 뱃지 | [badge/README.md](badge/README.md) |
| [ranking/](ranking/) | 누적 랭킹 | [ranking/README.md](ranking/README.md) |
| [chat/](chat/) | 채팅, 사진 업로드/조회 | [chat/README.md](chat/README.md) |
| [robot/](robot/) | 로봇 위치, 수거 통계, 히트맵 | [robot/README.md](robot/README.md) |

## Notes

- 현재 백엔드에 없는 alias 요청은 제거했다.
