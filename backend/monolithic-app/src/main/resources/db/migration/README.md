# Flyway migration notes

## Version gap

현재 migration 목록에는 `V3`, `V13`, `V14`, `V15`, `V21`, `V22` 결번이 있다.

결번은 이미 공유된 branch/MR 과정에서 migration 번호 충돌을 피하기 위해 이후 번호로 재배치한 결과다. 운영 DB에 적용된 migration 파일은 수정하거나 재사용하지 않는다.

## Current mapping

| Version | 용도 |
|---|---|
| `V1` | 초기 schema |
| `V2` | 기존 QR token unique index |
| `V4` ~ `V12` | 사용자/알림/랭킹/활동 로그 변경 |
| `V16` ~ `V20` | badge seed/backfill |
| `V23` | active QR session hash/TTL 전환 |
| `V24` | `qr_token_used` unique index 제거 |
| `V25` | ShedLock table |

## Rules

- 결번을 나중에 채우지 않는다.
- 이미 merge 된 migration 파일명과 내용을 수정하지 않는다.
- 충돌이 발생하면 가장 큰 현재 version 이후 번호로 새 migration을 추가한다.
- 운영 보정이 필요하면 기존 migration 수정이 아니라 보정 migration을 추가한다.

