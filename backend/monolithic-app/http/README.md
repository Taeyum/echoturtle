# Monolithic HTTP Requests

IntelliJ HTTP Client 기준 로컬 API 검증 파일 모음입니다.

## 공통 사용 순서

1. [auth/auth-test.local.http](auth/auth-test.local.http)에서 USER 또는 SUPER_ADMIN 테스트 JWT를 발급합니다.
2. 일반 API는 `Authorization: Bearer {{accessToken}}`을 사용합니다.
3. 권한 비교가 필요한 API는 `{{userAccessToken}}`, `{{superAdminAccessToken}}`을 사용합니다.
4. 쓰기 요청은 CSRF 출처 검증 때문에 `Origin: {{origin}}` 헤더를 포함합니다.

## 폴더 구성

| 폴더 | 용도 |
|---|---|
| [common/](common/) | health, info, JWKS |
| [auth/](auth/) | OAuth, refresh, logout, test JWT |
| [admin/](admin/) | SUPER_ADMIN 사용자 검색/관리 |
| [raid/](raid/) | 레이드 조회, 생성, 수정, 취소, 완료, 기록 |
| [participation/](participation/) | 참여 신청, 취소, QR 인증, 내 참여 이력 |
| [mypage/](mypage/) | 내 프로필, 알림 설정, 탈퇴 |
| [notification/](notification/) | 알림 inbox, 읽음 처리, 알림 설정 |
| [turtle/](turtle/) | 내 거북이, 활동 이력 |
| [badge/](badge/) | 뱃지 목록, 내 뱃지 |
| [ranking/](ranking/) | 랭킹 |
| [chat/](chat/) | 채팅, 사진 업로드 |
| [robot/](robot/) | 로봇 위치, 수거 통계, 히트맵 |
