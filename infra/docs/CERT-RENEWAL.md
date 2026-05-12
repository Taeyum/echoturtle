# 인증서 자동 갱신 운영 가이드

> Phase 6 #285 검증 사이클. 2026-05-12 시점 dry-run 실증.
> HSTS 30d 격상(#281) 직후라 cert renewal 실패 시 사이트 다운 위험 최대 — 본 문서로 동작 보증.

## 1. 현재 cert 매트릭스 (2026-05-12)

| Cert | 도메인 | 만료 | 자동 갱신 | 사용처 |
|---|---|---|---|---|
| `echoturtle.kr` | echoturtle.kr, www.echoturtle.kr | 2026-07-22 | ✅ standalone | 메인 사이트 |
| `argocd.echoturtle.kr` | argocd.echoturtle.kr, grafana.echoturtle.kr (SAN) | 2026-08-10 | ✅ standalone | ArgoCD / Grafana UI |
| `k14c205.p.ssafy.io` | k14c205.p.ssafy.io | 2026-07-22 | ❌ **disabled** | SSAFY 검수 도메인 |
| `p.ssafy.io` (와일드카드) | *.p.ssafy.io | 2026-07-19 | ❌ disabled | 사용처 없음 |

**disabled 처리**: `/etc/letsencrypt/renewal/*.conf` → `*.conf.disabled`로 rename. cert 파일 자체는 `/etc/letsencrypt/live/`에 그대로 보존되어 만료까지 정상 동작.

## 2. 갱신 흐름

```
certbot.timer (systemd, 매일 자동 실행)
  ↓
cert별 manifest 처리 (/etc/letsencrypt/renewal/*.conf, *.disabled 제외)
  ↓ (만료 30일 이내인 경우만)
pre-hook: docker stop echoturtle-nginx       ← 호스트 80/443 해제
  ↓
standalone authenticator: 80 포트 listen
  ↓
ACME HTTP-01 challenge (Let's Encrypt 서버 ↔ Node-A)
  ↓
새 cert 발급 + /etc/letsencrypt/live/<domain>/ 갱신
  ↓
post-hook: docker start echoturtle-nginx     ← nginx 재기동 (새 cert mount)
```

## 3. Hook 설정

### `/etc/letsencrypt/renewal-hooks/pre/01-nginx-stop.sh`
```bash
docker stop echoturtle-nginx
```

### `/etc/letsencrypt/renewal-hooks/post/01-nginx-start.sh`
```bash
docker start echoturtle-nginx
```

권한: `-rwxr-xr-x root:root`. 실행 가능 상태 필수.

**Hook은 갱신할 cert가 1개라도 있으면 묶음으로 1회씩 실행** (cert당 X). 즉 echoturtle.kr + argocd.echoturtle.kr 동시 갱신 시 nginx stop 1회 → 두 cert 갱신 → start 1회.

## 4. 2026-05-12 dry-run 검증 결과

### 4-1. echoturtle.kr
```
$ sudo certbot renew --cert-name echoturtle.kr --dry-run
...
Hook 'pre-hook' ran with output: echoturtle-nginx
Simulating renewal of an existing certificate for echoturtle.kr and www.echoturtle.kr
Congratulations, all simulated renewals succeeded:
  /etc/letsencrypt/live/echoturtle.kr/fullchain.pem (success)
Hook 'post-hook' ran with output: echoturtle-nginx
```
✅ pre-hook stop → simulation → post-hook start 전 흐름 정상.

### 4-2. argocd.echoturtle.kr
```
$ sudo certbot renew --cert-name argocd.echoturtle.kr --dry-run
...
Simulating renewal of an existing certificate for argocd.echoturtle.kr and grafana.echoturtle.kr
Congratulations, all simulated renewals succeeded:
  /etc/letsencrypt/live/argocd.echoturtle.kr/fullchain.pem (success)
```
✅ SAN(argocd + grafana) 통합 cert 정상 갱신 시뮬레이션.

### 4-3. nginx 사이트 응답 확인
```
$ curl -I https://echoturtle.kr
HTTP/2 200
strict-transport-security: max-age=2592000
```
✅ HSTS 30d 박혀있음. dry-run 후 nginx 정상 복귀.

## 5. SSAFY 도메인 HSTS 검증

`project_hsts_rampup.md` 5개 무사고 검증 중 4번 항목 (SSAFY 자체 사고 시 책임 전가 방지).

```
$ curl -sI https://k14c205.p.ssafy.io | grep -i "strict-transport-security"
(출력 없음)
```
✅ HSTS 헤더 미박힘 = 정상. SSAFY 도메인은 nginx `default.conf`에서 HSTS 미적용 server 블록(line 91-103)으로 분리 운영 중.

비교:
```
$ curl -sI https://echoturtle.kr | grep -i "strict-transport-security"
strict-transport-security: max-age=2592000
```
✅ 메인 도메인은 정상 박힘.

## 6. 트러블슈팅

### 6-1. `certbot renew` 전체 실행 시 hang

**증상**: 전체 dry-run이 `k14c205.p.ssafy.io` 처리 단계에서 멈춤. pre-hook으로 nginx stop된 상태로 장기 다운 위험.

**원인 추정** (확정 아님):
- SSAFY 측 방화벽이 외부 80 인바운드 차단 → ACME HTTP-01 challenge 실패
- 또는 ARI(ACME Renewal Info) retry-after 메타데이터로 인한 대기

**확인 흔적**: renewal conf의 authenticator는 3개 cert 모두 `standalone` 동일. 설정 차이 없음.

**대응 (#285에서 적용)**: `k14c205.p.ssafy.io.conf` → `.disabled`. 자동 갱신 대상에서 제외하여 cron이 매일 nginx 다운시킬 위험 차단. cert 파일 자체는 만료(2026-07-22)까지 정상 사용.

**후속 작업 (별도 이슈 예정)**: 만료 임박 시 수동 처리 — 옵션:
1. 수동 standalone 갱신 시도 (SSAFY 측에 80 인바운드 허용 요청)
2. SSAFY 도메인 사용 중단 (echoturtle.kr만 사용)
3. SSAFY 측에 cert 발급 요청

### 6-2. dry-run 후 nginx 복귀 실패

post-hook 실행 실패 시 nginx 다운 상태 지속. 수동 복구:
```bash
docker start echoturtle-nginx
docker ps | grep echoturtle-nginx   # Up 확인
curl -I https://echoturtle.kr        # 200 확인
```

### 6-3. cert 만료 임박 알림이 안 옴

certbot 자체 알림은 없음. 외부 모니터링 필요:
- UptimeRobot Free의 SSL expiry alert (현재 운영 중, `project_hsts_rampup.md` 참조)
- 또는 cron에 `certbot certificates` 결과 grep해서 알림

## 7. 정기 검증 절차 (분기 1회 권장)

```bash
# 1. cert 만료일 + 유효성 확인
sudo certbot certificates

# 2. hook 파일 존재 + 권한 확인
ls -la /etc/letsencrypt/renewal-hooks/{pre,post}/
test -x /etc/letsencrypt/renewal-hooks/pre/01-nginx-stop.sh && echo "pre OK"
test -x /etc/letsencrypt/renewal-hooks/post/01-nginx-start.sh && echo "post OK"

# 3. 우리 도메인만 안전 dry-run (k14c205 제외 — disabled 상태이므로 자동 제외)
sudo certbot renew --cert-name echoturtle.kr --dry-run
sudo certbot renew --cert-name argocd.echoturtle.kr --dry-run

# 4. 사이트 응답 정상 확인
curl -sI https://echoturtle.kr | grep -i "strict-transport-security"
curl -sI https://argocd.echoturtle.kr -k | head -5
curl -sI https://grafana.echoturtle.kr -k | head -5
```

## 8. 부록: nginx 백업 파일 누적

`/home/ubuntu/nginx/` 에 `default.conf.bak.*` 6개 누적 (config 변경 history):
- `default.conf.phase1a`
- `default.conf.bak.20260429-1014`
- `default.conf.bak.20260430-http2`
- `default.conf.bak.before-subdomains`
- `default.conf.bak.before-hsts-30d`
- `default.conf.pre-msa-20260511`

운영 영향 0. Phase 7 MSA 전환 시 nginx 폐기 시점에 일괄 정리 예정.

## 9. 관련 메모리·문서

- `project_hsts_rampup.md` — HSTS 1d→30d→1y 격상 일정 + 5개 무사고 검증 항목
- `docker_bind_mount_inode_trap.md` — nginx config `sed -i` 후 컨테이너 미반영 함정
- `argocd_local_access.md` — argocd/grafana subdomain cert 통합 SAN 구조
- `infra/docs/ROLLBACK.md` — cert 사고 시 4단계 롤백 시나리오
