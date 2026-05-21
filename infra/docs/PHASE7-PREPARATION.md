# Phase 7 사전 준비 (Phase 6 마무리 산물)

> Phase 6 #288 — Phase 7 진입 전 무해하게 미리 가능한 작업 + 진입 체크리스트.

## 1. Phase 7 목표 (요약)

- **모놀리식 → MSA 전환**: 기존 `monolithic-app` 컨테이너 → 여러 서비스 분리
- **CNI 교체 + NetworkPolicy enforce**: flannel → Calico/Cilium
- **cert-manager 도입**: 호스트 certbot → cluster 안에서 인증서 자동 발급
- **Traefik으로 80/443 통합**: Docker nginx 폐기, Traefik이 직접 진입
- **subdomain 분리**: `msa.echoturtle.kr` 별도 운영 → 안정화 후 `echoturtle.kr` 이관

상세 방향: `memory/phase6_direction.md`

## 2. 무해하게 미리 가능한 사전 작업

### 2-1. namespace 라벨 사전 박기 (즉시 가능)

기존 NetworkPolicy(`infra/k8s/network-policies/`)가 `namespaceSelector.matchLabels.name: <ns>` 매칭을 쓰는데, k8s 기본 namespace엔 `name` 라벨이 자동 박히지 않음. Phase 7에서 CNI 교체 후 enforce 시작될 때 즉시 동작하도록 미리 박아두면 좋음.

```bash
# Node-A 또는 kubectl 접근 가능한 머신
kubectl label namespace app name=app --overwrite
kubectl label namespace data name=data --overwrite
kubectl label namespace cache name=cache --overwrite
kubectl label namespace monitoring name=monitoring --overwrite
kubectl label namespace emqx name=emqx --overwrite
kubectl label namespace infra name=infra --overwrite

# 검증
kubectl get namespace --show-labels | grep "name="
```

**무해성**: flannel은 NetworkPolicy enforce 안 함 → 라벨만 추가, 동작 변화 0.

### 2-2. Calico 후보 사전 학습 (선택)

- 공식 가이드: https://docs.tigera.io/calico/latest/getting-started/kubernetes/k3s/quickstart
- 우리 환경 적합 backend: **VXLAN** (cross-VPC) 또는 **IPIP**
- `--flannel-backend=none` + `--disable-network-policy` k3s 옵션 필요

### 2-3. cert-manager 도입 사전 학습 (선택)

- 공식: https://cert-manager.io/docs/
- ClusterIssuer 설계: Let's Encrypt + HTTP-01 (또는 Cloudflare DNS-01)
- 기존 cert(`echoturtle.kr` 등) → cert-manager로 이관 절차 사전 매핑

## 3. Phase 7 진입 체크리스트

진입 직전 (Phase 6 종료 후) 점검 항목:

### A. 운영 안정성
- [ ] HSTS 1y 격상 완료 (`infra/docs/HSTS-1Y-PLAN.md`)
- [ ] cert 자동 갱신 1회 무사고 검증 (`infra/docs/CERT-RENEWAL.md`)
- [ ] monitoring stack OutOfSync 0 (Phase 6 #284 정리 후 유지)
- [ ] ROLLBACK.md 4단계 시나리오 최신 (Phase 6 #272)

### B. 데이터 보호
- [ ] `final_infra/` 외부 메모 최신화 (비번/key)
- [ ] DB 백업 절차 1회 dry-run
- [ ] PVC/PV 검증 (Grafana/Prometheus 등)

### C. 코드/매니페스트
- [ ] MSA 서비스 매니페스트 준비 (auth-service / engagement-service 등 — Phase 7에서 본격)
- [ ] namespace 라벨 박힘 (2-1 작업)
- [ ] ArgoCD Application 트리 검토 (현재 14개 → Phase 7에서 확장)

### D. 외부 의존
- [ ] SSAFY 도메인 처분 결정 (`infra/docs/SSAFY-CERT-EXPIRY-PLAN.md`)
- [ ] DNS A 레코드 변경 절차 사전 매핑 (Gabia)
- [ ] 발표/시연 일정과 충돌 없는 시간대 확보

## 4. Phase 7 전체 절차 초안

### 4-1. MSA 매니페스트 준비 (Phase 7 메인)
- 서비스별 Deployment + Service + Ingress
- spring boot 설정 분리
- DB schema 마이그레이션 도구 결정

### 4-2. msa.echoturtle.kr 별도 진입 (병행 운영)
- 가비아 DNS A 레코드 추가
- 호스트 nginx에 server 블록 추가 또는 Traefik 직접 진입
- 모놀리식은 echoturtle.kr 그대로 유지

### 4-3. CNI 교체 (자세한 절차: `infra/docs/CNI-NETWORKPOLICY.md`)
- cluster drain → flannel 제거 → Calico 설치 → NetworkPolicy enforce 검증

### 4-4. cert-manager 도입
- ClusterIssuer 생성
- 기존 cert → cert-manager 발급 cert로 이관
- 호스트 certbot renewal 폐기

### 4-5. Traefik 80/443 직접 진입
- Docker nginx 폐기
- Traefik NodePort 30080/30443 → 직접 80/443 (or Service LoadBalancer)
- nginx의 rate-limit / HSTS / proxy_pass 룰을 Traefik middleware로 이관

### 4-6. 모놀리식 → MSA 트래픽 cutover
- 5-10% canary
- 모니터링 (Phase 5 Grafana 대시보드 활용)
- 100% 전환 + 모놀리식 standby
- 안정화 1주 후 모놀리식 폐기

## 5. Phase 7 위험 항목

| 위험 | 영향 | 완화 |
|---|---|---|
| CNI 교체 중 cluster 네트워크 단절 | 시연 시 사이트 다운 | 시연 외 시간 + 미리 drain |
| cert-manager 발급 실패 | HTTPS 다운 | 기존 호스트 certbot cert 백업 보존 + fallback |
| MSA 서비스 간 통신 NetworkPolicy 차단 | 기능 일부 깨짐 | enforce 전 매니페스트 dry-apply 테스트 |
| Traefik 진입 후 nginx rate-limit 누락 | brute force 노출 | Traefik middleware로 이관 시 동시 검증 |

## 6. 관련 자료

- `memory/phase6_direction.md` — Phase 6/7 분리 배경 + 병행 운영 전략
- `memory/network_topology.md` — cross-VPC flannel + Calico 마이그레이션 영향
- `infra/docs/CNI-NETWORKPOLICY.md` — CNI 교체 상세 (Phase 6 #287)
- `infra/docs/HSTS-1Y-PLAN.md` — HSTS 1y 격상 (Phase 6 #288)
- `infra/docs/SSAFY-CERT-EXPIRY-PLAN.md` — SSAFY 도메인 정리 (Phase 6 #288)
- `infra/docs/CERT-RENEWAL.md` — cert 운영 가이드 (Phase 6 #285)
- `infra/docs/ROLLBACK.md` — 4단계 롤백 시나리오 (Phase 6 #272)
