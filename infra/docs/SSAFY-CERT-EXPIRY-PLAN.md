# SSAFY 검수 도메인(k14c205.p.ssafy.io) cert 만료 처리 계획

> Phase 6 #288 — **doc만**. 실 처리는 만료 임박 시점 (~2026-07 초).

## 1. 현재 상태

- Cert: `k14c205.p.ssafy.io` (단일 도메인)
- 만료일: **2026-07-22** (70일 남음, 2026-05-12 기준)
- 자동 갱신: **disabled** — Phase 6 #285에서 처리 (`k14c205.p.ssafy.io.conf.disabled`)
- 사용처:
  - 호스트 nginx `default.conf` line 94-103: SSAFY 전용 HTTPS server 블록 (HSTS 미적용)
  - 백엔드 CORS: `.env-prod` `CORS_ALLOWED_ORIGINS=https://echoturtle.kr,https://k14c205.p.ssafy.io`
  - k8s ingress: `infra/k8s/ingress/app-ingress.yaml` host

## 2. 자동 갱신 실패 원인 (추정)

Phase 6 #285 검증 중 `sudo certbot renew --dry-run` 전체 실행 → `k14c205.p.ssafy.io` 처리 단계에서 **hang 발생** (pre-hook으로 nginx stop된 채로 장기 대기).

3개 cert의 renewal conf 동일하게 `authenticator = standalone` → 설정 차이 X.

**원인 후보**:
1. SSAFY 측 방화벽이 외부 80 인바운드 차단 → ACME HTTP-01 challenge 실패 (가장 가능성 큼)
2. SSAFY DNS가 multi-A 또는 우리 Node-A 외 IP도 가리킴
3. SSAFY 측 정책 변화로 외부 도메인 접근 제한

## 3. 만료 임박 시 의사결정 트리

```
[D-30일 (2026-06-22)] SSAFY 검수 일정 확인
  ├─ 검수 기간이 7/22 이전 종료 예정?
  │   └─ YES → 옵션 A: 만료까지 그대로 사용, 만료 후 자연 폐기
  │
  ├─ 검수 기간이 7/22 이후로 계속?
  │   ├─ SSAFY 측 협조 가능?
  │   │   └─ YES → 옵션 C: SSAFY에 cert 발급 요청 또는 80 인바운드 허용 요청
  │   │   └─ NO → 옵션 B: 도메인 사용 중단 (echoturtle.kr만 사용)
  │   └─ 혼자 처리 가능한 방법?
  │       └─ 옵션 D: 수동 standalone 갱신 시도 (실패 시 옵션 B로 fallback)
```

## 4. 옵션별 처리 절차

### 옵션 A: 자연 폐기 (검수가 7/22 이전 종료)
- 작업 없음
- 만료 후 cert 자동 폐기 (Let's Encrypt 측 처리)
- `.env-prod` CORS에서 `https://k14c205.p.ssafy.io` 제거 (만료 후)
- nginx `default.conf`의 SSAFY server 블록 제거 또는 주석 처리
- k8s ingress yaml에서 host 제거

### 옵션 B: 도메인 사용 중단 (검수 계속이지만 갱신 불가)
- 검수 측에 `echoturtle.kr` 사용 안내
- `default.conf`의 SSAFY 블록 즉시 제거
- `.env-prod` CORS에서 SSAFY 도메인 제거
- nginx restart
- 영향: 검수 측이 SSAFY 도메인으로 들어오면 접속 불가 (alternative URL 안내)

### 옵션 C: SSAFY 측 협조 요청 (검수 계속 + 협조 가능)
- 요청 1: SSAFY가 cert 발급해서 우리에게 전달 (선호)
  - 수령 후 `/etc/letsencrypt/live/k14c205.p.ssafy.io/`에 배치
  - nginx restart
- 요청 2: SSAFY 측 방화벽에 80 인바운드 허용
  - 허용 받은 후 수동 갱신 시도 (옵션 D 절차)
- 협조 안 되면 옵션 B로 fallback

### 옵션 D: 수동 standalone 갱신 시도 (위험)
```bash
# Node-A에서 (nginx 다운 5초~)
docker stop echoturtle-nginx
sudo certbot certonly --standalone -d k14c205.p.ssafy.io
docker start echoturtle-nginx
```
- 성공 시: cert 갱신됨, renewal conf 재활성화 (`.disabled` → `.conf` rename) 가능
- 실패(hang 또는 challenge 실패) 시: 옵션 B 또는 C로 fallback
- **사이트 다운 5초~ 발생** — 발표/시연 시간 외 실행 필수

## 5. 권장 의사결정

| 검수 종료 시점 | 권장 옵션 |
|---|---|
| 7/22 이전 | A (자연 폐기) |
| 7/22 이후 + SSAFY 협조 가능 | C 요청 후 안 되면 D 시도 |
| 7/22 이후 + SSAFY 협조 없음 | D 시도 후 안 되면 B |

## 6. 사전 준비 (D-30일 이전, 즉 6/22 이전 가능)

- [ ] SSAFY 검수 일정 확인 (담당자 또는 코치에게)
- [ ] 옵션 B 대비: `default.conf`에서 SSAFY 블록 제거 PR 미리 준비 (머지는 만료 직전)
- [ ] 옵션 C 대비: SSAFY에 보낼 협조 요청 문구 초안 작성

## 7. 작업 시 주의

- **nginx config 변경**: `sed -i` 대신 직접 편집 + `docker restart` (`docker_bind_mount_inode_trap.md`)
- **HSTS 헤더 무결성**: SSAFY 블록은 HSTS 미적용 — 메인 echoturtle.kr 블록의 HSTS 헤더 손상 금지
- **CORS 변경 시**: 백엔드 재시작 또는 spring profile 재로드 필요

## 8. 관련 자료

- `memory/project_hsts_rampup.md` — SSAFY 도메인 HSTS 미박힘 정책
- `infra/docs/CERT-RENEWAL.md` — cert 자동 갱신 가이드 (Phase 6 #285)
- `home/ubuntu/nginx/default.conf` — SSAFY server 블록 line 91-103
