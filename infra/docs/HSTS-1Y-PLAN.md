# HSTS 1y 격상 계획 (Phase 6 마무리, 실제 격상은 별도 시점)

> Phase 6 #288 — **doc만**. 실 격상은 30d 무사고 게이트 통과 후 (~2026-06 중하순 예정).

## 1. 현재 상태

- 격상 단계: **2단계 30d (`max-age=2592000`)** — 2026-05-12 적용 완료 (#281)
- 운영 도메인: `echoturtle.kr`, `www.echoturtle.kr` (→ apex 301)
- nginx config 위치: 호스트 `~/nginx/default.conf` 라인 8 (HSTS 헤더)

## 2. 3단계 1y 격상 조건 (5게이트)

`project_hsts_rampup.md` 명시 — 모두 통과해야 격상.

| # | 게이트 | 검증 방법 |
|---|---|---|
| 1 | apex `echoturtle.kr` → 200 | UptimeRobot 5분 폴링 + 호스트 cron 1분 |
| 2 | `www.echoturtle.kr` → 301 | 위와 동일 |
| 3 | apex 응답에 HSTS 헤더 존재 | 호스트 cron grep 검증 |
| 4 | SSAFY 도메인(`k14c205.p.ssafy.io`)엔 HSTS **없음** | `curl -sI \| grep -i strict-transport-security` 출력 없어야 정상 |
| 5 | Let's Encrypt cert 만료까지 60일 이상 | `certbot certificates` 확인 |

**+1 추가 게이트 (Phase 6 #285 도출)**:
6. 인증서 자동 갱신 1회 무사고 검증 — 30d 적용 후 1회는 갱신 사이클 통과해야 안심

## 3. 격상 시점 추산

- HSTS 30d 적용일: **2026-05-12**
- 무사고 검증 기간: **30일** → 2026-06-11 이후 게이트 통과 가능
- cert 자동 갱신 사이클: echoturtle.kr 만료 2026-07-22 → 30일 전인 **2026-06-22 자동 갱신 예상**
- **격상 가능 시점: 2026-06-22 ~ 2026-06-30** (cert 갱신 검증 후)

## 4. 격상 절차 (실 시점에 실행)

### 4-1. 사전 점검
```bash
# Node-A SSH
# 1. 모든 게이트 검증
curl -I https://echoturtle.kr   # HTTP/2 200
curl -I https://www.echoturtle.kr  # 301
curl -sI https://echoturtle.kr | grep -i "strict-transport-security"  # max-age=2592000
curl -sI https://k14c205.p.ssafy.io | grep -i "strict-transport-security"  # 출력 없음
sudo certbot certificates  # echoturtle.kr 만료까지 60일+ 또는 갱신 직후

# 2. UptimeRobot 알림 이력 30일간 0건 확인 (계정 pt.ssafy.1@gmail.com)
# 3. 호스트 cron 5게이트 검증 알림 이력 0건 확인
```

### 4-2. 격상 적용
```bash
# nginx config 백업
cp ~/nginx/default.conf ~/nginx/default.conf.bak.before-hsts-1y

# max-age 변경 (직접 편집 권장, sed -i는 inode 함정)
nano ~/nginx/default.conf
# 또는 vi로 'max-age=2592000' → 'max-age=31536000' 변경
# (변경 라인 1-2곳, echoturtle.kr + www 둘 다)

# inode 함정 회피 — 컨테이너 재시작 (~5초 다운타임)
docker restart echoturtle-nginx
docker ps | grep echoturtle-nginx  # Up 확인
```

### 4-3. 적용 후 검증 (15분 이내)
```bash
curl -sI https://echoturtle.kr | grep -i "strict-transport-security"
# max-age=31536000 박혀있어야 함

# 다른 머신에서 검증
curl -sI https://echoturtle.kr | grep -i "strict-transport-security"

# UptimeRobot, 호스트 cron 알림 모니터링 (24h)
```

## 5. ⚠️ 1y 격상 후 절대 금지 (1년 회수 불가)

- `add_header Strict-Transport-Security` 라인 **삭제 금지**
- echoturtle.kr 도메인 **만료/이관 금지** (Gabia)
- 인증서 **자동 갱신 실패 방치 금지** — 사이트 1년 다운 직결
- HTTP/2 → HTTP/1.x downgrade 금지 (HSTS는 무관하지만 운영 일관성)

## 6. 사고 시 대응 (1y 적용 후)

HSTS는 한 번 박힌 max-age를 서버가 못 풀어줌. 사고 시:

| 시나리오 | 대응 |
|---|---|
| 인증서 만료 + 갱신 실패 | 최우선: 인증서 수동 갱신 (`certbot renew --force-renewal`). 안 되면 nginx 임시 중단으로 HSTS 미배포 → 새 방문자는 HTTP 가능 (하지만 기존 방문자는 HSTS 박혀있어 차단됨, 사이트 다운) |
| nginx 설정 사고로 HSTS 누락 | 즉시 복원. 새 방문자만 영향, 기존 HSTS 박힌 방문자는 정상 |
| 도메인 이관/만료 | 최악 시나리오 — 1년 동안 새 SSL 인증서 없으면 사이트 못 들어옴. **준비 무관 회수 불가** |

## 7. 1y 적용 이후 정리

- UptimeRobot Free 계정 → 1주일 후 monitor disable + 계정 정리 (`project_hsts_rampup.md` 명시)
- 호스트 cron 검증은 유지 (장기 모니터링)
- 메모리 `project_hsts_rampup.md` → "완료" 상태로 갱신

## 8. 관련 자료

- `memory/project_hsts_rampup.md` — 5게이트 + 격상 일정 + 모니터링 도구
- `memory/docker_bind_mount_inode_trap.md` — nginx config 변경 시 inode 함정
- `infra/docs/CERT-RENEWAL.md` — cert 자동 갱신 동작 (Phase 6 #285)
