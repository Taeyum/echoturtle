# ArgoCD 운영 가이드 — OutOfSync 노이즈 분류

> Phase 6 #284에서 누적 OutOfSync 정리하면서 작성. 진짜 drift vs cosmetic OutOfSync 판별 기준.

## 1. ArgoCD CR self-manage 한계 (root.yaml)

`echoturtle-root` Application은 자기 자신을 GitOps로 관리하려는 chicken-and-egg 구조. ArgoCD가 자체 CR을 reconcile하면서 일부 default field를 채워 desired vs live 차이가 생긴다.

### 관찰되는 cosmetic 차이

| 위치 | 차이 | 처리 |
|---|---|---|
| `spec.source.directory.jsonnet: {}` | live에만 채워짐 (k8s default) | 무시 |
| `spec.source.directory.recurse` | git에 `false` 명시했지만 live에선 unset일 수 있음 | 무시 (이미 명시 완료) |
| `spec.syncPolicy.syncOptions[]` 순서 | YAML 정렬 차이 | 무시 |

### 왜 손대지 않는가
- root.yaml은 **부트스트랩 시 1회 `kubectl apply -f`로 박힌 후 ArgoCD 자체가 reconcile**한다
- 진짜 drift 발생 시 → 매뉴얼하게 `kubectl apply -f infra/k8s/infra/argocd/applications/root.yaml -n argocd` 재실행
- 자식 Applications(monitoring/argo-rollouts 등)는 root가 만든 거라 root 자체의 OutOfSync는 무해

## 2. OutOfSync 종류와 처리 결정 트리

```
OutOfSync 발견
  │
  ├─ default field 채움 (action, revisionHistoryLimit, terminationGracePeriodSeconds 등)
  │   ├─ chart 우리가 명시 가능 → values.yaml에서 명시 (예: #284 ServiceMonitor relabel.action)
  │   └─ chart 광범위/제어불가 → ignoreDifferences + jqPathExpressions로 흡수
  │
  ├─ chart가 매번 새로 생성 (randAlphaNum password, checksum annotation, timestamp)
  │   └─ ignoreDifferences + jsonPointers로 제외 (예: monitoring-grafana adminPassword)
  │
  ├─ ArgoCD CR self-manage 한계 (root.yaml)
  │   └─ 무시
  │
  └─ 진짜 drift (우리 git 값 ≠ live)
      ├─ SelfHeal=true → ArgoCD가 자동 복구
      └─ 안 됨 → 수동 조사 (누가 kubectl edit 했나? webhook 충돌?)
```

## 3. 현재 적용된 정리 (#284 시점)

### A. ServiceMonitor relabel `action: replace` 명시
- 위치: `infra/k8s/monitoring/values.yaml` kubelet.serviceMonitor.relabelings
- 효과: 우리 ServiceMonitor의 default field 채움 OutOfSync 해소

### B. ServiceMonitor `action` field 광범위 흡수
- 위치: `infra/k8s/infra/argocd/applications/monitoring.yaml` ignoreDifferences
- 효과: chart 기본 ServiceMonitor(apiserver/coredns/etcd 등)의 `relabelings/metricRelabelings.action` default 채움 흡수
- 주의: jqPathExpressions로 특정 필드만 무시 — 다른 필드 drift는 여전히 검출

### C. Grafana adminPassword + checksum (#198 이전)
- chart `randAlphaNum`이 매번 새 값 → 실제 비번은 cluster의 기존 값 유지
- 처리: jsonPointers로 `Secret /data/admin-password` + `Deployment .../annotations/checksum~1secret` 제외

## 4. 새 ignoreDifferences 추가 시 체크

- [ ] 명시 가능한 default field인가? → 먼저 values.yaml에서 명시 시도
- [ ] 흡수해도 진짜 drift 검출에 영향 없는가?
- [ ] `jqPathExpressions` 사용 시 path expression이 실제로 매치되는지 ArgoCD UI에서 확인 (`?` 옵셔널 사용 권장)
- [ ] 코멘트로 **이유와 issue 번호 명시** (왜 이 필드를 무시하는지)

## 5. 진짜 drift 디버깅

ArgoCD UI에서 OutOfSync 클릭 → "Diff" 탭:
- 좌측(live) vs 우측(desired) 한 줄씩 비교
- 좌측에만 있는 field → k8s default 또는 누군가 수동 변경
- 우측에만 있는 field → 우리 git 변경이 아직 적용 안 됨 (sync 누르거나 SelfHeal 대기)
- 양쪽 값이 다름 → 진짜 drift, 누가 변경했는지 audit log 조사

## 6. 참고

- [ArgoCD ignoreDifferences 공식 문서](https://argo-cd.readthedocs.io/en/stable/user-guide/diffing/)
- 본 repo: `infra/k8s/infra/argocd/applications/*.yaml` (각 Application의 ignoreDifferences 코멘트)
- 이슈 #284 — 본 가이드 작성 트리거
