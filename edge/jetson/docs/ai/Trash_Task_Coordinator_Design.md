# Trash Task Coordinator Design

날짜: 2026-05-18  
범위: 쓰레기 발견 순서 기반 두리/마리 작업 분배, Nav2 이동, MQTT 상태 보고  
상태: 설계 초안

## 목적

현재 perception/MQTT pipeline은 쓰레기를 발견하면 서버로 `trash_detected`를 보낼 수 있다.

```text
RealSense/YOLO
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
```

다음 단계에서는 발견된 쓰레기를 로봇 작업으로 바꿔야 한다.

```text
쓰레기 발견
  -> 작업 queue에 추가
  -> 담당 로봇 선택
  -> Nav2 goal 전송
  -> 쓰레기 위치 도착
  -> MQTT trash_status_update 보고
```

이 문서는 그 중간 역할을 하는 `trash_task_coordinator` 설계를 정리한다.

## 전제

초기 테스트/데모에서는 복잡한 우선순위 대신 발견 순서를 기준으로 처리한다.

```text
정책:
  발견 순서 FIFO

두리:
  SUCTION 가능
  PUSH 가능

마리:
  PUSH 가능
```

작업 분배의 목표는 단순하다.

```text
SUCTION 작업:
  두리 queue에 넣는다.

PUSH 작업:
  마리 queue에 넣는다.

두리 queue가 비었고 두리가 작업 가능하면:
  마리 queue에서 가장 오래된 PUSH 작업을 가져와 처리할 수 있다.
```

즉 두리는 `SUCTION`과 `PUSH`를 모두 처리할 수 있는 fallback worker이고, 마리는 `PUSH` 중심 worker로 둔다.

## 전체 흐름

```text
/confirmed_trash
  -> trash_task_coordinator
      -> duri_queue
      -> mari_queue
      -> Nav2 goal
      -> trash_status_update
```

상세 흐름:

```text
1. /confirmed_trash 수신
2. trash_type, cleaning_method, position 추출
3. MQTT trash_detected는 기존 trash_event_bridge가 서버로 전송
4. coordinator는 cleaning_method 기준으로 queue에 작업 추가
5. 사용 가능한 로봇이 있으면 queue에서 작업 pop
6. 작업 할당 MQTT status_update 전송
7. Nav2 goal로 쓰레기 map 좌표 전송
8. Nav2 result로 도착 확인
9. 도착하면 MQTT status_update 전송
```

## 역할 분리

| 컴포넌트 | 역할 |
|---|---|
| `realsense_3d_publisher` | RGB-D + YOLO로 카메라 기준 3D 탐지 |
| `detection_transformer` | 카메라 좌표를 `map` 좌표로 변환 |
| `trash_aggregator` | 여러 프레임 누적 후 `/confirmed_trash` 발행 |
| `trash_event_bridge` | `/confirmed_trash`를 MQTT `trash_detected`로 서버에 보고 |
| `trash_task_coordinator` | 쓰레기 작업 queue 관리, Nav2 이동, 상태 보고 |
| Nav2 | 주어진 map 좌표로 로봇 이동 |

`trash_event_bridge`와 `trash_task_coordinator`는 둘 다 `/confirmed_trash`를 볼 수 있다. 역할은 다르다.

```text
trash_event_bridge:
  "쓰레기를 발견했다"를 서버에 알림

trash_task_coordinator:
  "이 쓰레기를 누가 처리하러 갈지"를 결정하고 이동시킴
```

## 작업 데이터 구조

coordinator 내부 작업은 최소한 아래 값을 가진다.

```text
trash_id
trash_type
cleaning_method
position
confidence
created_at
assigned_robot_id
state
```

예:

```json
{
  "trash_id": "trash_20260518_duri_000001",
  "trash_type": "CIGARETTE_BUTT",
  "cleaning_method": "SUCTION",
  "position": {
    "x": 2.1,
    "y": 3.4,
    "z": 0.0
  },
  "confidence": 0.87,
  "assigned_robot_id": null,
  "state": "PENDING"
}
```

## queue 정책

### 1. 기본 분배

```text
if cleaning_method == "SUCTION":
    duri_queue.append(task)
else:
    mari_queue.append(task)
```

현재 9클래스 기준:

| YOLO class | MQTT `trash_type` | `cleaning_method` | 기본 queue |
|---|---|---|---|
| `cigarette` | `CIGARETTE_BUTT` | `SUCTION` | 두리 |
| `bottle_cap` | `BOTTLE_CAP` | `SUCTION` | 두리 |
| `plastic_bag` | `PLASTIC_BAG` | `PUSH` | 마리 |
| `paper` | `PAPER` | `PUSH` | 마리 |
| `plastic_bottle` | `PLASTIC_BOTTLE` | `PUSH` | 마리 |
| `can` | `CAN` | `PUSH` | 마리 |
| `plastic_container` | `PLASTIC_CONTAINER` | `PUSH` | 마리 |
| `styrofoam` | `STYROFOAM` | `PUSH` | 마리 |
| `glass_bottle` | `GLASS_BOTTLE` | `PUSH` | 마리 |

### 2. 두리 fallback 정책

두리는 `SUCTION`과 `PUSH`가 모두 가능하므로, 두리 queue가 비어 있고 두리가 놀고 있으면 마리 queue에서 하나 가져갈 수 있다.

```text
if duri is available:
    if duri_queue:
        assign(duri, duri_queue.popleft())
    elif mari_queue:
        assign(duri, mari_queue.popleft())
```

마리는 PUSH 중심이므로 마리 queue에서만 작업을 가져간다.

```text
if mari is available:
    if mari_queue:
        assign(mari, mari_queue.popleft())
```

### 3. 발견 순서 보존

각 queue 안에서는 FIFO를 지킨다.

```text
먼저 발견된 cigarette
  -> 두리 queue 앞쪽

먼저 발견된 plastic_bottle
  -> 마리 queue 앞쪽
```

단, 두리 queue와 마리 queue는 서로 다른 queue이므로 전체 시스템에서 완전한 전역 FIFO는 아니다. 정책은 정확히 말하면 다음과 같다.

```text
작업 종류별 FIFO
두리 idle 시 PUSH queue 도와주기
```

전역 FIFO가 꼭 필요하면 하나의 global queue를 두고 로봇 capability를 검사해야 한다. 하지만 초기 데모에서는 queue 두 개가 더 단순하고 디버깅하기 쉽다.

## 로봇 상태 기준

coordinator는 각 로봇이 작업 가능한 상태인지 알아야 한다.

초기 구현에서는 아래 상태를 작업 가능 상태로 본다.

```text
IDLE
PATROLLING
RETURNING_TO_POINT 완료 후 PATROLLING으로 돌아온 상태
```

작업 중 상태:

```text
SUCTION_APPROACHING
SUCTION_EXECUTING
SUCTION_VERIFYING
PUSH_APPROACHING
PUSH_EXECUTING
PUSH_VERIFYING
RETURNING_TO_POINT
ERROR
EMERGENCY_STOPPED
```

초기 테스트에서는 상태 추적을 coordinator 내부 변수로 시작할 수 있다. 이후 `robot_status` topic이나 Nav2 action result와 연결한다.

## MQTT 상태 보고

`trash_detected`는 기존 `trash_event_bridge`가 보낸다.

coordinator는 처리 과정에서 `trash_status_update`를 보낸다.

### 1. 작업 할당

서버에 "이 쓰레기는 특정 로봇이 처리하기로 했다"는 의미를 준다.

```json
{
  "type": "trash_status_update",
  "data": {
    "plogging_id": "plogging_test_001",
    "trash_id": "trash_20260518_duri_000001",
    "trash_state": "ASSIGNED",
    "robot_state": "SUCTION_APPROACHING",
    "assigned_robot_id": "turtle_duri_001"
  }
}
```

현재 message schema의 필수 필드는 `trash_id`, `plogging_id`, `trash_state`, `robot_state`이다. `assigned_robot_id`는 서버와 협의 후 추가 필드로 넣는 것을 권장한다.

### 2. 접근 시작

Nav2 goal을 보낸 직후:

```json
{
  "type": "trash_status_update",
  "data": {
    "plogging_id": "plogging_test_001",
    "trash_id": "trash_20260518_duri_000001",
    "trash_state": "APPROACHING",
    "robot_state": "SUCTION_APPROACHING"
  }
}
```

### 3. 쓰레기 위치 도착

Nav2 goal 성공 결과를 받으면:

```json
{
  "type": "trash_status_update",
  "data": {
    "plogging_id": "plogging_test_001",
    "trash_id": "trash_20260518_duri_000001",
    "trash_state": "CLEANING",
    "robot_state": "SUCTION_EXECUTING"
  }
}
```

이 메시지를 오늘 테스트에서는 "도착했다"의 성공 기준으로 사용할 수 있다.

### 4. 처리 완료

실제 흡입/밀기 장치까지 붙으면:

```json
{
  "type": "trash_status_update",
  "data": {
    "plogging_id": "plogging_test_001",
    "trash_id": "trash_20260518_duri_000001",
    "trash_state": "COMPLETED_SUCCESS",
    "robot_state": "RETURNING_TO_POINT"
  }
}
```

오늘 테스트에서는 처리 장치가 완성되지 않았다면 `CLEANING`까지만 보내도 충분하다.

## Nav2 연동

coordinator는 map 좌표를 Nav2 goal로 바꿔야 한다.

입력 position:

```json
{
  "x": 2.1,
  "y": 3.4,
  "z": 0.0
}
```

Nav2 goal:

```text
frame_id: map
pose.position.x = 2.1
pose.position.y = 3.4
pose.orientation = 목표 yaw
```

초기에는 yaw를 단순하게 둘 수 있다.

```text
orientation.w = 1.0
```

나중에는 로봇이 쓰레기를 바라보도록 yaw를 계산한다.

```text
yaw = atan2(trash_y - robot_y, trash_x - robot_x)
```

주의:

```text
쓰레기 좌표 바로 위로 goal을 찍으면 로봇이 쓰레기를 밟거나 밀어버릴 수 있다.
```

따라서 실제 처리에서는 쓰레기 좌표에서 약간 떨어진 접근 pose를 계산하는 것이 좋다.

```text
approach_distance:
  SUCTION: 0.2m ~ 0.4m
  PUSH: 0.4m ~ 0.8m
```

초기 테스트에서는 단순히 쓰레기 좌표 근처로 goal을 찍고, 도착 MQTT가 나가는지만 확인한다.

## 오늘 테스트 권장 범위

오늘은 coordinator 전체 자동화보다 아래를 먼저 검증한다.

```text
1. 자율주행 팀원이 RViz/Nav2 goal로 도착 지점까지 이동
2. 그 앞의 쓰레기를 AI pipeline이 감지
3. /confirmed_trash의 map 좌표 확인
4. trash_event_bridge가 trash_detected MQTT 전송
5. 그 position 근처로 자율주행 팀원이 goal 다시 찍음
6. 로봇이 쓰레기 위치 근처 도착
7. 임시로 trash_status_update MQTT 전송
```

이 테스트의 목표:

```text
탐지 좌표가 map 기준으로 맞는지
그 좌표가 Nav2 goal로 이동 가능한지
도착 상태를 서버가 받을 수 있는지
```

## 다음 구현 단계

### Phase A. 수동 도착 보고

작업:

```text
trash_status_update를 수동 publish하는 dev script 또는 CLI 작성
```

목표:

```text
로봇이 쓰레기 위치에 도착했을 때 서버에 CLEANING 상태가 들어가는지 확인
```

### Phase B. 단일 로봇 coordinator

작업:

```text
/confirmed_trash 1개를 받아 Nav2 goal 전송
Nav2 도착 시 trash_status_update 전송
```

목표:

```text
두리 단독으로 감지 -> 이동 -> 도착 보고 자동화
```

### Phase C. 두리/마리 queue coordinator

작업:

```text
duri_queue, mari_queue 구현
SUCTION/PUSH 분배
두리 fallback으로 마리 queue 작업 지원
로봇별 상태 추적
```

목표:

```text
발견 순서 기반 멀티로봇 작업 분배
```

### Phase D. 서버 주도 분배로 이전 검토

작업:

```text
서버가 trash_detected를 보고 CLEAN_TRASH command를 발행
로봇은 command를 받아 Nav2 goal 수행
```

목표:

```text
멀티로봇 전체 정책을 BE가 관리
Edge coordinator는 명령 실행자로 축소
```

## 열어둘 질문

| 질문 | 이유 |
|---|---|
| `assigned_robot_id`를 `trash_status_update.data`에 넣을지 | 서버 화면에서 어떤 로봇이 처리 중인지 표시하기 위함 |
| 도착 상태를 `CLEANING`으로 볼지 별도 `ARRIVED`가 필요한지 | 현재 schema에는 `ARRIVED`가 없음 |
| 두리가 PUSH 작업을 가져갈 때 서버에 cleaning_method를 바꿔야 하는지 | trash 자체의 처리 방식은 PUSH로 유지하는 것이 자연스러움 |
| Nav2 goal은 쓰레기 좌표 그대로 보낼지 접근 pose로 보낼지 | 실제 충돌/밀림 방지 |
| queue 관리를 Edge에서 할지 BE에서 할지 | 초기 데모와 운영 구조 책임 분리 |
