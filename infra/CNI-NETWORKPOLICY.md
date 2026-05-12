# CNI / NetworkPolicy 현황과 Phase 7 마이그레이션 계획

> Phase 6 #287 — 구현은 Phase 7. **현재 NetworkPolicy 매니페스트는 정의만 있고 실제 동작 X**라는 사실 명문화.

## TL;DR

| 항목 | 상태 |
|---|---|
| 현재 CNI | **flannel** (k3s 기본 backend, VXLAN) |
| NetworkPolicy enforce | ❌ **불가** (flannel 미지원) |
| 기존 매니페스트 | ✅ 3개 정의됨, ⚠️ **효과 0** |
| 실제 pod-to-pod 격리 | ❌ 모든 namespace의 모든 pod 상호 접근 가능 |
| 운영 시각 | 매니페스트 존재 = 보안 적용된 것처럼 보임 (**false sense of security**) |
| 향후 계획 | Phase 7 MSA 전환 시 CNI 교체 → enforce 시작 |

## 1. 현재 CNI: flannel

- k3s 기본 backend: **flannel VXLAN** (UDP 8472)
- Pod CIDR: `10.42.0.0/16`, Service CIDR: `10.43.0.0/16`
- cross-VPC(Node-A SSAFY VPC ↔ Node-B/C 개인 VPC) 환경에서 **퍼블릭 IP outer-encap** (참조: `memory/network_topology.md`)
- **NetworkPolicy controller 없음** — manifest를 apply해도 ignore됨

### flannel의 한계
flannel은 의도적으로 L3 forwarding 기능만 제공. NetworkPolicy enforce를 위한 packet filtering(iptables/eBPF 규칙)을 안 함. 매니페스트는 k8s API server에 저장되지만 dataplane에서 강제되지 않음.

## 2. 기존 NetworkPolicy 매니페스트 분석

`infra/k8s/network-policies/` 3개. **의도된 정책 구조는 잘 짜여있음** — CNI 교체 후 그대로 enforce되면 의미 있는 격리.

### 2-1. `allow-app-internal.yaml` (namespace: `app`)
```yaml
# app namespace 전체 pod에 적용
# Ingress 허용:
#  - app namespace 내부
#  - emqx namespace (MQTT 브로커 → 앱)
#  - 모든 외부(80, 8080) — ingress controller/NodePort 진입
```
**역할**: 앱 pod 보호. 의도되지 않은 namespace에서의 접근 차단 + 외부 진입은 표준 포트만.

### 2-2. `deny-external-to-data.yaml` (namespace: `data`)
```yaml
# data namespace 전체 pod에 적용
# Ingress 허용:
#  - app namespace에서 5432(PostgreSQL), 9092(Kafka), 8083(Kafka Connect)
#  - data namespace 내부
#  - monitoring namespace (Prometheus scrape)
```
**역할**: DB/메시징 보호. **다른 namespace에서 직접 DB 접근 차단** — 가장 강력한 격리 효과.

### 2-3. `deny-external-to-cache.yaml` (namespace: `cache`)
```yaml
# cache namespace 전체 pod에 적용
# Ingress 허용:
#  - app namespace에서 27017(MongoDB), 6379(Redis)
#  - cache namespace 내부
#  - monitoring namespace
```
**역할**: 캐시/도큐먼트 DB 보호. data와 동일 패턴.

### 공통 패턴
- **podSelector: {}** — namespace 전체 pod 대상
- **policyTypes: [Ingress]** — egress는 무제한 (안티패턴 아님; 내부 통신 유연성)
- **namespaceSelector + matchLabels.name** — namespace에 `name: <namespace>` 라벨이 박혀있어야 매칭됨 → **확인 필요**

## 3. CNI 교체 옵션 비교 (Phase 7 후보)

| CNI | NetworkPolicy | eBPF | k3s 호환 | 학습 곡선 | 추천도 |
|---|---|---|---|---|---|
| **Calico** | ✅ 표준 + Global(Calico CRD) | ✅ (v3.20+) | k3s `--flannel-backend=none` 후 설치 | 중간 | ⭐⭐⭐ |
| **Cilium** | ✅ + L7(HTTP/gRPC) | ✅ 네이티브 | k3s 호환 | 큼 | ⭐⭐⭐ |
| **canal** (flannel + Calico policy) | ✅ Calico policy만 사용 | ❌ | k3s 호환 | 작음 | ⭐⭐ |
| **k3s built-in (kube-router)** | ✅ (실험적) | ❌ | k3s `--flannel-backend=...` 옵션 | 작음 | ⭐ |

### 추천: **Calico** (Phase 7 작업 시점에 재평가)
- 운영 사례 풍부, 문서/커뮤니티 좋음
- VXLAN 또는 IPIP backend로 cross-VPC 환경(우리 현재 셋업) 유지 가능
- Cilium은 더 강력하지만 학습 곡선 + 1년차 프로젝트엔 과함

## 4. Phase 7 마이그레이션 절차 초안

> ⚠️ **CNI 교체는 cluster 전체 네트워크 단절을 동반** — 시연/발표 기간 외 진행 필수.

```
[0단계] 준비
  ├─ Calico chart/manifest 버전 핀
  ├─ 기존 NetworkPolicy 정책 검토(현 3개 + Phase 7 추가 정책)
  └─ 롤백 절차 사전 작성 (k3s --flannel-backend 옵션 복원)

[1단계] cluster drain + flannel 제거
  ├─ kubectl drain --ignore-daemonsets <each node>
  ├─ k3s 재시작 with --flannel-backend=none, --disable-network-policy
  └─ /etc/cni/net.d/* 정리

[2단계] Calico 설치
  ├─ helm install calico (또는 manifest apply)
  ├─ pod CIDR 일치 확인 (10.42.0.0/16 유지)
  └─ cross-VPC 통신 검증 (Node-A ↔ Node-B/C)

[3단계] NetworkPolicy enforce 검증
  ├─ namespace 라벨 박힘 확인 (kubectl label ns <name> name=<name>)
  ├─ 정책 위반 시도 (data namespace에서 외부 pod이 5432 접근 시도) → DROP 확인
  └─ 정상 트래픽 영향 0 검증

[4단계] uncordon
  └─ 정상 트래픽 복원
```

### 라벨 보강 (Phase 7 사전 작업으로 미리 가능)
NetworkPolicy의 `namespaceSelector.matchLabels.name: app` 매칭을 위해 각 namespace에 라벨 박아둬야 함. k3s/k8s 기본 namespace에 `name` 라벨이 자동으로 박히지 않으므로 명시:
```bash
kubectl label namespace app name=app
kubectl label namespace data name=data
kubectl label namespace cache name=cache
kubectl label namespace monitoring name=monitoring
kubectl label namespace emqx name=emqx
kubectl label namespace infra name=infra
```
→ 지금 박아도 무해 (NetworkPolicy 효과 없으므로). Phase 7 진입 시 즉시 enforce 가능.

## 5. 단기 완화책 (Phase 6 동안, CNI 교체 전)

flannel로는 격리 못 함. 대신 다른 layer에서 보호:

### 5-1. 외부 진입 통제
- **호스트 nginx**(echoturtle-nginx)가 80/443 TLS 종단 + reverse proxy. 직접 cluster 노출 X
- ArgoCD/Grafana는 subdomain + 인증 필수
- EMQX는 standalone 외부 노출(8883) — Phase 6 S3/S4에서 TLS + 클라이언트 인증 추가 예정

### 5-2. Secret 보호
- DB password 등은 k8s Secret으로 (git 평문 X 정책, #60)
- `final_infra/` 외부 메모로 관리
- ArgoCD `ignoreDifferences`로 chart의 random adminPassword가 cluster 값 덮어쓰지 않게 보호 (#198)

### 5-3. RBAC
- ServiceAccount별 권한 최소화 (현재 default ServiceAccount 사용 중인 pod 있는지 audit 필요 — 별도 이슈 후보)

### 5-4. Pod SecurityContext
- runAsNonRoot, readOnlyRootFilesystem 등은 매니페스트별 검토 (별도 이슈 후보)

### 5-5. 운영적 보호
- ArgoCD selfHeal=true 활성 → 누가 cluster 안에서 임의로 매니페스트 변경해도 git 상태로 복원
- monitoring 알림으로 비정상 pod 활동 조기 발견

## 6. 운영자 체크리스트

- [x] 매니페스트 3개 헤더 주석 추가 (#287)
- [x] 본 문서 작성 (#287)
- [ ] Phase 7 진입 시 namespace 라벨 사전 박기 (위 5-1 명령)
- [ ] Phase 7 진입 시 Calico vs Cilium 최종 결정
- [ ] CNI 교체 일정 시연/발표 외 시점으로 조율

## 7. 발표·문서 표현 주의

❌ "NetworkPolicy로 namespace 격리 적용"  
✅ "NetworkPolicy 매니페스트 정의 완료, Phase 7 CNI 교체 시 enforce 시작"

## 8. 관련 자료

- `memory/network_topology.md` — flannel VXLAN cross-VPC 구조
- `memory/phase6_direction.md` — Phase 6 S6 후순위 결정 배경
- `memory/monitoring_stack.md` — monitoring namespace의 scrape 동작
- `infra/k8s/network-policies/` — 매니페스트 본체 3개
- [Calico 설치 가이드 (참고)](https://docs.tigera.io/calico/latest/getting-started/kubernetes/k3s/quickstart)
