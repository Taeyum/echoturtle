# 🐢 EchoTurtle 젯슨 ↔ 백엔드 MQTT 연결 가이드 (하드웨어팀용)

> **개발 단계는 로컬 평문 mosquitto 로, 운영(prod) 은 TLS 로 echoturtle.kr 에 붙는다.**
> 환경변수 한 두개 바꾸면 두 모드 전환 가능 — 코드는 그대로 유지.
> **순서대로 한 단계씩** 진행해주세요. 막히면 그 단계의 결과를 그대로 인프라팀에 알려주시면 됩니다.

**대상**: 젯슨에서 코드를 짜는 분 (Python 가능 가정)
**최종 갱신**: 2026-05-15
**문의**: 은태현 (Mattermost 인프라 채널)

---

## 📑 진행 순서 요약

```
[0] 비밀번호 받기 (운영 환경용, 나중에만 필요)
       ↓
[1] 젯슨 사전 준비 (paho-mqtt, 시간 동기화)
       ↓
[2] 로컬 dev 브로커 띄우기 (평문 1883)  ←─── 개발/디버깅은 여기서만
       ↓
[3] dev 환경에서 round-trip 검증
       ↓
[4] 본인 코드 작성 + dev 에서 반복 (Wireshark, 자기 subscribe 디버깅 자유)
       ↓
[5] prod 운영 브로커 연결 테스트 (TLS 8883)  ←─── 최종 통합 시점에만
       ↓
[6] prod 에서 도착 확인 + 정식 통합
       ↓
[7] 명령 수신(downlink) 핸들러 구현 — commands / manual-control subscribe + command_result 회신
```

> 핵심: **개발 사이클은 모두 dev (로컬 평문)** 에서 돌리세요. prod 는 "준비 다 됐을 때 한 번에 통합 테스트" 용도.

---

## 0단계 — 인프라팀에서 받을 것 (운영 모드 전환 시점에만)

은태현이 별도로 보내드릴 항목 1개를 받으세요. **이것은 코드/Git 에 절대 하드코딩하지 마세요.**

| 받을 항목 | 받는 채널 | 용도 |
|---|---|---|
| MQTT 비밀번호 (40자) | Mattermost DM (받자마자 1Password 같은 비밀번호 매니저로 옮기기) | prod 운영 브로커 인증 |
| `IOT_API_KEY` (40자, 사진 업로드 쓸 때만) | Mattermost DM | presigned URL 발급 호출 인증 — 9단계 참고 |

운영 브로커 정보 (참고용, 비밀 아님):
- 브로커 주소: **`echoturtle.kr`**
- 포트: **`8883`** (TLS 전용)
- 사용자명: **`iot-server`**

> ❓ "비밀번호는 우리가 만들어야 하나요?" → **아닙니다.** 인프라팀이 이미 만들어둔 것을 받기만 하면 됩니다.
> ❓ "비밀번호를 dev 단계에서도 써야 하나요?" → **아닙니다.** dev 는 익명/임의 비밀번호 사용. 운영 비밀번호는 [5단계] 운영 전환 시점에만 필요.

---

## 1단계 — 젯슨 사전 준비 (10분, 1회)

젯슨 터미널에서:

```bash
# 1) Python paho-mqtt 라이브러리 설치
pip3 install paho-mqtt

# 2) CLI 도구 (디버깅용)
sudo apt update && sudo apt install -y mosquitto-clients

# 3) Docker (로컬 dev 브로커 띄울 때 사용)
# 젯슨에 이미 깔려있을 가능성 높음. 없으면:
#   sudo apt install -y docker.io
#   sudo usermod -aG docker $USER && newgrp docker

# 4) 시간 동기화 — TLS 인증서 유효기간 검증에 필요 (prod 모드 시점에 필수)
sudo timedatectl set-timezone Asia/Seoul
sudo systemctl enable --now systemd-timesyncd
date    # → Asia/Seoul (KST) 표시 + 현재 시각 확인
```

---

## 2단계 — 로컬 dev 브로커 띄우기 (5분)

**dev 단계의 핵심**: 자기 머신에서 자기 자신에 publish/subscribe 해서 코드 자체를 검증. 인터넷 / TLS / 운영 의존 다 빼고 시작.

```bash
# 익명 허용 + 평문 1883 으로 mosquitto 컨테이너 띄우기
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'

# 잠시 대기
sleep 2

# 동작 확인 (자기한테 publish → 자기가 subscribe)
docker exec -d dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
docker exec dev-mqtt mosquitto_pub -t 'eco-turtle/test' -m 'hello'
docker logs dev-mqtt | tail -5
```

✅ **로그에 `New connection from ...` + `eco-turtle/test hello` 같은 출력이 보이면 dev 환경 준비 끝.**

```bash
# 별도 터미널에서 실시간 모든 메시지 보기 (개발 중 계속 켜두면 편함)
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

평문이라 **Wireshark / tcpdump 로 패킷 직접 캡처해서 디버깅 가능**:
```bash
sudo tcpdump -i any -A port 1883
```

---

## 3단계 — dev 환경에서 첫 publish (5분)

운영 비밀번호 없이 한 줄로:

```bash
mosquitto_pub \
  -h localhost -p 1883 \
  -t 'eco-turtle/robots/turtle_small_001/status' \
  -m '{"message_id":"msg_dev_001","type":"heartbeat","robot_id":"turtle_small_001","robot_name":"테스트","timestamp":"2026-05-15T15:00:00+09:00","data":{"state":"IDLE"}}'
```

2단계에서 띄워둔 subscribe 창에 이 메시지가 즉시 보이면 끝. 이제 본격 코드 작성.

---

## 4단계 — Python 샘플 코드 (env-var 토글)

`jetson_mqtt_sample.py`:

```python
"""
EchoTurtle Jetson MQTT 샘플 (dev/prod 토글)

- 환경변수:
    MQTT_HOST            (default: echoturtle.kr)
    MQTT_PORT            (default: 8883)
    MQTT_USE_TLS         (default: true)         "false" 면 평문
    MQTT_USERNAME        (default: iot-server)
    IOT_MQTT_PASSWORD    (default: "")           prod 모드에선 필수, dev 익명 모드면 빈 값 OK
"""
import os
import ssl
import json
import time
import uuid
from datetime import datetime, timezone, timedelta

import paho.mqtt.client as mqtt

# ─── 환경변수 기반 설정 ─────────────────────────────────
BROKER_HOST = os.getenv("MQTT_HOST", "echoturtle.kr")
BROKER_PORT = int(os.getenv("MQTT_PORT", "8883"))
USE_TLS     = os.getenv("MQTT_USE_TLS", "true").lower() == "true"
USERNAME    = os.getenv("MQTT_USERNAME", "iot-server")
PASSWORD    = os.getenv("IOT_MQTT_PASSWORD", "")

ROBOT_ID    = "turtle_small_001"   # 본인 디바이스에 맞게
ROBOT_NAME  = "작은 거북이"
KST         = timezone(timedelta(hours=9))

print(f"[config] broker={BROKER_HOST}:{BROKER_PORT} tls={USE_TLS} user={USERNAME}")

# ─── 콜백 ─────────────────────────────────────────────
def on_connect(client, userdata, flags, reason_code, properties):
    print(f"[connect] rc={reason_code}")
    if reason_code != 0:
        raise SystemExit(f"connect failed (rc={reason_code}) — 인증 또는 망 확인")

def on_publish(client, userdata, mid, reason_code=None, properties=None):
    print(f"[publish ack] mid={mid}")

# ─── 클라이언트 ────────────────────────────────────────
client = mqtt.Client(
    callback_api_version=mqtt.CallbackAPIVersion.VERSION2,
    client_id=f"jetson-{ROBOT_ID}",   # 디바이스마다 고유해야 함
    protocol=mqtt.MQTTv5,
)

# dev 익명 모드면 비밀번호 비어있어도 OK. prod 면 환경변수 필수.
if USERNAME and PASSWORD:
    client.username_pw_set(USERNAME, PASSWORD)
elif USERNAME:
    client.username_pw_set(USERNAME)   # username 만 (anonymous-ish)

if USE_TLS:
    client.tls_set(tls_version=ssl.PROTOCOL_TLSv1_2)

client.on_connect = on_connect
client.on_publish = on_publish

client.connect(BROKER_HOST, BROKER_PORT, keepalive=60)
client.loop_start()
time.sleep(1)   # connect 완료 대기

# ─── publish 헬퍼 ───────────────────────────────────────
def now_iso():
    return datetime.now(KST).isoformat(timespec="seconds")

def msg_id():
    return f"msg_{datetime.now(KST).strftime('%Y%m%d')}_{uuid.uuid4().hex[:6]}"

# ─── 예시 1: 쓰레기 감지 한 번 ─────────────────────────
trash_detected = {
    "message_id": msg_id(),
    "type": "trash_detected",
    "robot_id": ROBOT_ID,
    "robot_name": ROBOT_NAME,
    "timestamp": now_iso(),
    "data": {
        "trash_id": "trash_0001",
        "plogging_id": "plogging_20260515_001",
        "class_id": 0,
        "class_name": "cigarette",
        "cleaning_method": "SUCTION",
        "confidence": 0.92,
        "position": {
            "frame_id": "map",
            "x": 1.8,
            "y": 3.9,
            "z": 0,
            "unit": "m",
        },
        "observedAt": now_iso(),
    },
}
client.publish(
    f"eco-turtle/robots/{ROBOT_ID}/events",
    json.dumps(trash_detected, ensure_ascii=False),
    qos=1,
)

# ─── 예시 2: 5초 간격 heartbeat 5번 ────────────────────
for _ in range(5):
    heartbeat = {
        "message_id": msg_id(),
        "type": "heartbeat",
        "robot_id": ROBOT_ID,
        "robot_name": ROBOT_NAME,
        "timestamp": now_iso(),
        "data": {"state": "IDLE"},
    }
    client.publish(
        f"eco-turtle/robots/{ROBOT_ID}/status",
        json.dumps(heartbeat, ensure_ascii=False),
        qos=1,
    )
    time.sleep(5)

client.loop_stop()
client.disconnect()
print("done")
```

### dev 모드 실행 (개발 중 99% 이 모드)

```bash
# 환경변수: 로컬 평문 mosquitto 가리키기
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
unset IOT_MQTT_PASSWORD   # 익명 모드라 비밀번호 불필요

python3 jetson_mqtt_sample.py
```

✅ **`[config] broker=localhost:1883 tls=False ...` 출력 + 메시지가 dev-mqtt 의 subscribe 창에 보이면 성공.**

이 상태에서:
- 코드 마음대로 수정/재실행 가능 (운영 영향 없음)
- Wireshark / tcpdump 로 패킷 그대로 들여다보기 가능
- 시계 어긋나도 동작
- 인터넷 끊겨도 동작

→ **모든 개발/디버깅은 이 모드에서.**

---

## 5단계 — prod 운영 브로커 연결 테스트 (최종 통합 시점에만)

코드가 dev 에서 잘 도는 게 확인되면, 환경변수만 바꿔서 prod 운영 브로커로 보내봅니다.

### 5-1. 사전 확인 — 망에서 8883 outbound 가능한지

```bash
python3 -c "import socket; s=socket.create_connection(('echoturtle.kr',8883),timeout=5); print('PORT OK'); s.close()"
```

`PORT OK` 가 떠야 통과. timeout 이면 망 변경 필요.

### 5-2. 비밀번호를 환경변수로 (history 에 안 남게)

```bash
read -sp "IOT_MQTT_PASSWORD: " IOT_MQTT_PASSWORD
export IOT_MQTT_PASSWORD
echo
```

### 5-3. prod 모드로 같은 코드 실행

```bash
# dev 환경변수 해제 → 기본값(prod)으로 fallback
unset MQTT_HOST MQTT_PORT MQTT_USE_TLS

python3 jetson_mqtt_sample.py
```

✅ **`[config] broker=echoturtle.kr:8883 tls=True ...` + `[connect] rc=0` + `[publish ack] mid=N` 이 6번 찍히면 성공.**

### 5-4. 인프라팀에 도착 확인 요청

Mattermost 에 한 줄:
> "🐢 prod 첫 publish 보냈어요, 도달 확인 부탁드려요"

은태현이 30초 안에 백엔드 로그 + Mongo 적재 여부 확인해서 응답합니다.

---

## 6단계 — 토픽 5채널 (publish 방향 — 젯슨이 보내는 토픽)

| 용도 | 토픽 | envelope.type 예 |
|---|---|---|
| 로봇 생존 / 상태 보고 | `eco-turtle/robots/{robot_id}/status` | `heartbeat`, `robot_status` |
| 로봇 도메인 이벤트 | `eco-turtle/robots/{robot_id}/events` | `trash_detected`, `person_detected`, `trash_status_update`, `command_result` |
| 로봇 오류 | `eco-turtle/robots/{robot_id}/errors` | `error_report` |
| 쓰레기통 상태 | `eco-turtle/bins/{bin_id}/status` | `bin_status` |
| 쓰레기통 이벤트 | `eco-turtle/bins/{bin_id}/events` | `bin_event` |

⚠️ `commands` / `manual-control` 채널은 서버→로봇 방향. **이쪽으로 publish 하면 무시됨.** subscribe 만 — **11단계 참고**.

### subscribe 측 채널 2종 (서버 → 잿슨, **11단계 본문**)

| 용도 | 토픽 | envelope.type |
|---|---|---|
| 로봇 명령 (자율/정지/비상정지/음성/표현 등 10종 action) | `eco-turtle/robots/{robot_id}/commands` | `command` |
| 수동 조종 (조이스틱) | `eco-turtle/robots/{robot_id}/manual-control` | `manual_control` |

각 토픽 QoS=1, retained=false. 명령 처리 결과는 `events` 채널로 `command_result` 회신 (11단계 11-5 참고).

### 페이로드 envelope (모든 메시지 공통)

```json
{
  "message_id": "msg_YYYYMMDD_xxxxxx",
  "type": "trash_detected | robot_status | heartbeat | ...",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-15T15:00:00+09:00",
  "data": { "...type 별 스키마..." }
}
```

- `message_id`: 본인 로컬에서 unique 하면 충분
- `type`: 소문자 snake_case (백엔드 분기 키)
- `robot_id` / `bin_id`: **토픽 안의 device_id 와 일치** (불일치하면 토픽 우선)
- `timestamp`: ISO 8601 + timezone (`+09:00` KST 권장)
- `data`: type 마다 다름 → **`messages/message_schema.md` 참고** (그쪽에서 만든 명세)

### `trash_detected.data` 필수 필드 보강

백엔드 MSA validation 기준으로 `trash_detected`는 `trash_type` 대신 `class_id`, `class_name`을 보냅니다.

```json
{
  "trash_id": "trash_0001",
  "class_id": 4,
  "class_name": "plastic_bottle",
  "confidence": 0.41,
  "position": {
    "frame_id": "map",
    "x": 1.2,
    "y": 3.4,
    "z": 0.0,
    "unit": "m"
  },
  "observedAt": "2026-05-20T15:10:32+09:00",
  "image_url": "https://echoturtle.kr/api/v1/iot/media/binary?key=..."
}
```

TrashClass enum 매핑:

| class_id | class_name |
|---:|---|
| 0 | `cigarette` |
| 1 | `bottle_cap` |
| 2 | `plastic_bag` |
| 3 | `paper` |
| 4 | `plastic_bottle` |
| 5 | `can` |
| 6 | `plastic_container` |
| 7 | `styrofoam` |
| 8 | `glass_bottle` |

---

## 7단계 — 운영 권장 (실수 방지)

1. **client_id 는 디바이스마다 고유.** 같은 client_id 가 두 디바이스에서 동시 connect 하면 broker 가 한쪽을 끊음.
   - ✅ `jetson-turtle_small_001`, `jetson-turtle_big_001`
   - ❌ 둘 다 `jetson-001`

2. **재연결 자동화.** 네트워크 끊김 자주 일어남.
   ```python
   client.reconnect_delay_set(min_delay=1, max_delay=120)
   ```

3. **QoS=1** 사용. 0 은 손실, 2 는 오버헤드 큼.

4. **JSON 한글 인코딩.** `json.dumps(..., ensure_ascii=False)` 필수.

5. **payload 1MB 미만.** 이미지/depth 는 URL 만 보내고 본체는 별도 업로드 (📷 사진 업로드 절차는 10단계 참고).

6. **시계 어긋남 5분 이내 유지** (prod TLS 모드에서 필수). systemd-timesyncd 켜두기 (1단계).

7. **비밀번호는 환경변수로만.** 코드/git/도커이미지에 절대 X.

8. **dev/prod 전환은 환경변수로만.** 코드 하드코딩 X — `os.getenv` 패턴 유지.

---

## 8단계 — 도착 확인하는 방법 (prod 단계)

publish 한 직후 인프라팀에:
> "🐢 message_id=xxx 보냈어요, 도착 확인 부탁드려요"

30초 안에 확인 답변 드립니다. 자주 확인 필요하면 인프라팀이 모니터링 명령 알려드릴 수 있어요.

---

## 9단계 — 📷 쓰레기 사진 업로드 (선택)

`trash_detected` envelope 의 `data.image_url` 에 사진 URL 을 넣으려면 다음 절차를 따릅니다.
**버킷이 비공개라 S3 PutObject 를 디바이스가 직접 못 합니다** — 백엔드가 발급해 주는 **presigned PUT URL** 로만 업로드 가능.

### 9-1. 흐름

```
1) 디바이스 → 백엔드:  POST /api/v1/iot/media/presigned   (X-IoT-API-Key)
2) 백엔드 → 디바이스:  { upload_url, image_url, object_key, expires_in }
3) 디바이스 → S3:      PUT upload_url   (multipart 아님, raw binary)
4) 디바이스 → MQTT:    eco-turtle/robots/{id}/events  (envelope.data.image_url = 위 image_url)
5) 프론트:             <img src="{image_url}">   ← 백엔드 relay 엔드포인트가 받아 S3 stream
```

- **`image_url` 은 백엔드 도메인** (`https://echoturtle.kr/api/v1/iot/media/binary?key=...`) 으로 옴 — S3 직접 URL 아님.
- 디바이스 측 추가 인증 없이 누구나(프론트도) `image_url` 을 GET 가능.
- presigned `upload_url` TTL = 5분. 만료되면 다시 발급.

### 9-2. presigned URL 발급 — `X-IoT-API-Key` 인증

```
POST https://echoturtle.kr/api/v1/iot/media/presigned
Headers:
  X-IoT-API-Key: <env IOT_API_KEY (인프라팀이 별도 발급)>
  Content-Type:  application/json
  Origin:        https://echoturtle.kr     # ← CSRF 필터 통과용, 고정값
Body:
  {"robot_id": "turtle_small_001", "content_type": "image/jpeg"}
```

응답 (200):
```json
{
  "upload_url": "https://echoturtle-media.s3.ap-northeast-2.amazonaws.com/iot/trash/turtle_small_001/01950...jpg?X-Amz-Algorithm=...",
  "image_url":  "https://echoturtle.kr/api/v1/iot/media/binary?key=iot%2Ftrash%2Fturtle_small_001%2F01950...jpg",
  "object_key": "iot/trash/turtle_small_001/01950...jpg",
  "expires_in": 300
}
```

허용 contentType: `image/jpeg`, `image/png`, `image/webp` 만. 외 거부.

### 9-3. Python 샘플 (envelope 안에 image_url 박기)

```python
import os, requests, json

API_BASE = os.getenv("BACKEND_BASE_URL", "https://echoturtle.kr")
API_KEY  = os.environ["IOT_API_KEY"]  # 인프라팀 발급

def upload_trash_photo(robot_id: str, jpeg_bytes: bytes) -> str:
    # 1) presigned 발급
    r = requests.post(
        f"{API_BASE}/api/v1/iot/media/presigned",
        headers={
            "X-IoT-API-Key": API_KEY,
            "Origin":        API_BASE,        # ← 필수
            "Content-Type":  "application/json",
        },
        json={"robot_id": robot_id, "content_type": "image/jpeg"},
        timeout=5,
    )
    r.raise_for_status()
    body = r.json()

    # 2) S3 직접 PUT (Content-Type 헤더가 presign 시점과 정확히 일치해야 함)
    put = requests.put(body["upload_url"], data=jpeg_bytes,
                       headers={"Content-Type": "image/jpeg"}, timeout=15)
    put.raise_for_status()

    # 3) MQTT envelope 에 박을 외부 URL 반환
    return body["image_url"]
```

이후 trash_detected envelope:
```python
envelope = {
    "message_id": "msg_20260518_0001",
    "type":       "trash_detected",
    "robot_id":   robot_id,
    "timestamp":  "2026-05-18T15:00:00+09:00",
    "data": {
        "trash_id":      "trash_0001",
        "class_id":      0,
        "class_name":    "cigarette",
        "confidence":    0.92,
        "position":      {"frame_id": "map", "x": 1.8, "y": 3.9, "z": 0, "unit": "m"},
        "observedAt":    "2026-05-18T15:00:00+09:00",
        "image_url":     upload_trash_photo(robot_id, jpeg_bytes),  # ← 백엔드 relay URL
        # ... 나머지 필드
    }
}
client.publish(f"eco-turtle/robots/{robot_id}/events", json.dumps(envelope, ensure_ascii=False), qos=1)
```

### 9-4. dev 모드에서는?

dev 는 백엔드 없이 로컬 mosquitto 만 띄우는 시나리오라 사진 업로드는 **prod 백엔드에 붙어야** 동작. 두 가지 패턴 중 하나:
- (간편) MQTT 만 dev, presigned 호출은 prod 백엔드(`https://echoturtle.kr`) 에 직접 — `IOT_API_KEY` 만 환경변수로 받으면 됨
- (오프라인) 사진 업로드 생략 — envelope 에서 `image_url` 필드를 빼면 됨 (필수 아님)

### 9-5. 트러블슈팅 (사진 업로드 전용)

| 증상 | 원인 | 조치 |
|---|---|---|
| presigned 401 `missing X-IoT-API-Key` | 헤더 누락 | `X-IoT-API-Key` 정확히 (대소문자 무관, 값 일치) |
| presigned 403 `AUTH_CSRF_REJECTED` | `Origin` 헤더 누락 | `Origin: https://echoturtle.kr` 추가 |
| presigned 400 `IOT_003` | robot_id 가 비었거나 `[a-zA-Z0-9_-]` 외 문자 | 토픽의 device_id 와 동일하게 |
| presigned 400 `IOT_004` | contentType 이 허용 외 | jpeg/png/webp 중 선택 |
| S3 PUT 403 `SignatureDoesNotMatch` | PUT 의 Content-Type 이 presign 시 보낸 값과 다름 | 두 값 동일하게 (`image/jpeg`) |
| S3 PUT 403 expired | upload_url 5분 초과 | 다시 발급 |
| `image_url` GET 404 `IOT_006` | objectKey 잘못됨 | image_url 통째로 (수정 없이) 사용 |
| `image_url` 이미지가 broken | S3 PUT 자체가 실패했을 가능성 | PUT 응답 status 확인, presigned 재발급 후 재시도 |

---

## 10단계 — 트러블슈팅

### dev 환경 (localhost:1883 평문)

| 증상 | 원인 | 조치 |
|---|---|---|
| `Connection refused (111)` | dev-mqtt 컨테이너 안 떠 있음 | `docker ps` 로 확인, `docker start dev-mqtt` |
| dev 에선 잘 되는데 메시지가 prod 에 안 감 | 환경변수 unset 안 함 | `env | grep MQTT` 로 확인, dev 변수 unset |

### prod 환경 (echoturtle.kr:8883 TLS)

| 증상 | 원인 | 조치 |
|---|---|---|
| `socket.timeout` / `Connection timed out` | 망에서 8883 outbound 막힘 | 다른 망 (핫스팟 등) 으로 변경. 5-1 의 port-check 부터 재확인 |
| `[connect] rc=4` (Bad username/password) | 비밀번호 오타 / 환경변수 미주입 | `echo "${IOT_MQTT_PASSWORD:0:4}"` 로 앞 4자 확인 (비어있으면 export 안 됨) |
| `[connect] rc=5` (Not authorized) | 위와 동일 | 인프라팀에 비밀번호 재확인 |
| `ssl.SSLCertVerificationError: hostname mismatch` | IP 로 접속함 | 반드시 `MQTT_HOST=echoturtle.kr` 도메인으로 |
| `ssl.SSLError: certificate is not yet valid` | 젯슨 시계 어긋남 | `date` 확인, NTP 동기화 (1단계) |
| `ssl.SSLError: unable to get local issuer certificate` | CA bundle 오래됨 | `sudo apt install --reinstall ca-certificates` |
| `ssl.SSLError: WRONG_VERSION_NUMBER` | TLS 안 켬 (MQTT_USE_TLS=false 인데 8883 으로 붙음) | `export MQTT_USE_TLS=true` |
| publish ack 됐는데 백엔드에 도달 안 함 | 토픽 오타 / envelope 필드 누락 | 토픽 스펠링 + envelope 4필드(message_id/type/timestamp/data) 확인 |
| 사진 관련 문제 | presigned 발급 / S3 PUT / image_url 등 | **9단계 사진 업로드** 섹션 + 9-5 트러블슈팅 표 참고 |
| 한글이 `??` 또는 `\uxxxx` 로 보임 | `ensure_ascii=True` (기본값) | `json.dumps(..., ensure_ascii=False)` 추가 |
| 잠시 후 연결이 끊김 | 같은 client_id 가 다른 곳에서 connect | client_id 고유하게 |

---

## 11단계 — 🤖 명령 수신 (서버 → 로봇)

지금까지는 잿슨이 백엔드에 데이터를 publish 하는 방향(uplink)이었다면, 이제 반대 방향(downlink) — 백엔드가 잿슨에게 **명령을 보내는** 흐름. 잿슨이 두 토픽을 subscribe 해서 action 을 처리하고 결과를 회신합니다.

### 11-1. 흐름

```
[운영자가 프론트 버튼 클릭]
        ↓
백엔드 POST /api/v1/iot/robots/{robot_id}/commands  (SUPER_ADMIN JWT 인증)
        ↓
백엔드가 envelope 조립 → mosquitto publish
        ↓ eco-turtle/robots/{robot_id}/commands  (QoS=1)
잿슨이 subscribe 로 수신 → data.action 보고 처리 → command_result 회신
        ↓ eco-turtle/robots/{robot_id}/events  (QoS=1, type="command_result")
백엔드가 결과 적재
```

### 11-2. 구독해야 할 토픽 2개

| 토픽 | 용도 | 빈도 |
|---|---|---|
| `eco-turtle/robots/{robot_id}/commands` | 단발성 명령 (10종 action) | 운영자 클릭 시 |
| `eco-turtle/robots/{robot_id}/manual-control` | 수동 조종 (조이스틱) | 운영자 입력 시 (저빈도) |

연결 시점에 두 토픽 모두 QoS=1 로 subscribe. retained 메시지는 발행 안 함.

### 11-3. envelope 형태

#### commands 토픽
```json
{
  "message_id": "msg_20260517_<32hex>",
  "type": "command",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-17T15:00:00+09:00",
  "command_id": "cmd_20260517_<32hex>",
  "data": {
    "action": "START_PATROL"
  }
}
```

#### manual-control 토픽
```json
{
  "message_id": "msg_20260517_<32hex>",
  "type": "manual_control",
  "robot_id": "turtle_small_001",
  "timestamp": "2026-05-17T15:00:00+09:00",
  "command_id": "cmd_20260517_<32hex>",
  "data": {
    "linear_x": 0.5,
    "angular_z": 0.1
  }
}
```

- `command_id`: 백엔드가 발급한 명령 식별자 — **command_result 회신 시 그대로 echo 해야 매칭됨**
- `data.action`: 10종 중 하나 (아래 표)
- `data.linear_x` / `data.angular_z`: `[-1.0, 1.0]` 범위 (m/s, rad/s)

### 11-4. 10종 action 의미 + 추가 데이터

| action | 의미 | 필수 `data` 필드 |
|---|---|---|
| `START_PATROL` | 자율 배회 시작 | 없음 |
| `STOP` | 현재 동작 정지 후 대기 | 없음 |
| `RESUME` | 비상정지/일시정지 해제 | 없음 |
| `END_PLOGGING` | 작업 중단 + 시작 위치 복귀 + 종료 | 없음 |
| `EMERGENCY_STOP` | 즉시 비상정지 | 없음 |
| `RETURN_TO_POINT` | 지정 지점으로 복귀 | 없음 (또는 추후 좌표) |
| `SET_MODE_MANUAL` | 수동 조종 모드 진입 | 없음 |
| `SET_MODE_AUTO` | 자율 모드 복귀 | 없음 |
| `SPEAK` | 음성/문장 출력 | `text` |
| `EXPRESS` | LED/고개/동작 표현 | `expression` |

> ⚠️ **`CLEAN_TRASH` 제거됨** — 하드웨어팀 협의로 자동 쓰레기 처리 명령은 사용하지 않기로 결정. 쓰레기 감지 (`trash_detected`, uplink) 는 그대로 유지. 명령 발행은 운영자가 STOP / RETURN_TO_POINT / SPEAK 등으로 수동 제어.

알 수 없는 action 이 와도 잿슨 측에서 `command_result` 로 `success=false`, `error_code="UNSUPPORTED_ACTION"` 회신 권장.

### 11-5. command_result 회신 (의무)

명령 처리 후 반드시 회신. 토픽은 **`events` 채널** (`eco-turtle/robots/{robot_id}/events`), envelope.type = `command_result`.

```json
{
  "message_id": "msg_20260517_<로컬>",
  "type": "command_result",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-17T15:00:02+09:00",
  "command_id": "<수신한 command_id 그대로>",
  "data": {
    "success": true
  }
}
```

실패 시:
```json
"data": {
  "success": false,
  "error_code": "COMMAND_REJECTED",
  "message": "이미 정지 상태입니다"
}
```

- `command_id` 가 매칭 키 — 백엔드가 어느 명령의 결과인지 식별
- `error_code` 권장값: `UNSUPPORTED_ACTION`, `INVALID_DATA`, `COMMAND_REJECTED`, `EXECUTION_FAILED`, `TIMEOUT`

### 11-6. Python 샘플 (subscribe + dispatch)

기존 `4단계` 의 publisher 코드 옆에 subscribe 핸들러를 같이 두는 패턴.

```python
import json, time

def on_connect(client, userdata, flags, rc, properties=None):
    if rc != 0:
        print(f"[connect] rc={rc}"); return
    robot_id = os.environ["ROBOT_ID"]                # 예: turtle_small_001
    client.subscribe(f"eco-turtle/robots/{robot_id}/commands", qos=1)
    client.subscribe(f"eco-turtle/robots/{robot_id}/manual-control", qos=1)
    print(f"[connect] subscribed for {robot_id}")

def on_message(client, userdata, msg):
    try:
        env = json.loads(msg.payload.decode("utf-8"))
    except Exception as e:
        print(f"[recv] invalid JSON: {e}"); return

    if env.get("type") == "command":
        handle_command(client, env)
    elif env.get("type") == "manual_control":
        handle_manual(env)
    else:
        print(f"[recv] unknown type={env.get('type')}")

def handle_command(client, env):
    command_id = env.get("command_id")
    action = (env.get("data") or {}).get("action")
    robot_id = env.get("robot_id")
    success, error_code, message = dispatch_action(action, env.get("data") or {})
    # 회신 (events 채널 + type=command_result)
    result = {
        "message_id": f"msg_{int(time.time()*1000)}",
        "type": "command_result",
        "robot_id": robot_id,
        "robot_name": env.get("robot_name"),
        "timestamp": current_iso_kst(),
        "command_id": command_id,
        "data": (
            {"success": True}
            if success
            else {"success": False, "error_code": error_code, "message": message}
        ),
    }
    client.publish(
        f"eco-turtle/robots/{robot_id}/events",
        json.dumps(result, ensure_ascii=False),
        qos=1,
    )

def handle_manual(env):
    data = env.get("data") or {}
    apply_velocity(data.get("linear_x", 0.0), data.get("angular_z", 0.0))

def dispatch_action(action, data):
    """10종 action 처리. 반환: (success: bool, error_code: str|None, message: str|None)"""
    handlers = {
        "START_PATROL":    lambda d: start_patrol(),
        "STOP":            lambda d: stop_now(),
        "RESUME":          lambda d: resume_motion(),
        "END_PLOGGING":    lambda d: end_plogging(),
        "EMERGENCY_STOP":  lambda d: emergency_stop(),
        "RETURN_TO_POINT": lambda d: return_to_start(),
        "SET_MODE_MANUAL": lambda d: set_mode("manual"),
        "SET_MODE_AUTO":   lambda d: set_mode("auto"),
        "SPEAK":           lambda d: speak(d["text"]),
        "EXPRESS":         lambda d: express(d["expression"]),
    }
    h = handlers.get(action)
    if h is None:
        return False, "UNSUPPORTED_ACTION", f"unknown action {action}"
    try:
        h(data)
        return True, None, None
    except KeyError as e:
        return False, "INVALID_DATA", f"missing field {e}"
    except Exception as e:
        return False, "EXECUTION_FAILED", str(e)

# client.on_connect = on_connect
# client.on_message = on_message
```

`dispatch_action` 안의 실제 동작 함수 (`start_patrol()`, `stop_now()` 등) 은 잿슨 측에서 구현. 백엔드는 envelope 보내는 역할만 합니다.

### 11-7. 운영 권장 사항 (downlink 전용)

1. **command_result 는 빨리** — 백엔드가 timeout 으로 실패 처리할 수 있음. 즉시 처리 가능하면 1초 이내 회신, 오래 걸리는 작업이면 `success=true` 로 일단 회신 후 별도 `robot_status` 로 진행 상황 보고
2. **EMERGENCY_STOP 우선** — 다른 처리 중이어도 즉시 우선 처리
3. **manual_control 의 빈도** — 데모용은 클릭 단위 (저빈도) 라 그대로 처리. 만약 고빈도 (50~100Hz) 입력이 오면 잿슨 측에서 timeout (마지막 입력 후 0.5s 이상 새 입력 없으면 정지) 처리 권장
4. **알 수 없는 action / 필드 누락** — 백엔드가 검증을 1차로 하지만 잿슨도 방어 코드 두기 (UNSUPPORTED_ACTION / INVALID_DATA 로 회신)
5. **명령 처리 중 같은 action 재수신** — at-least-once 라 중복 가능. `command_id` 로 dedup 권장 (마지막 N 개 command_id 로컬 cache)

### 11-8. 트러블슈팅 (downlink 전용)

| 증상 | 원인 | 조치 |
|---|---|---|
| commands 토픽 메시지 안 옴 | subscribe 안 함 / 다른 robot_id | `on_connect` 안에서 정확한 robot_id 로 subscribe 했는지 확인 |
| envelope JSON parse 실패 | UTF-8 디코딩 누락 | `msg.payload.decode("utf-8")` |
| command_result 가 백엔드에 도달 안 함 | events 토픽이 아니라 commands 로 잘못 발행 | events 채널로 publish |
| 백엔드가 매칭 못 함 | command_id echo 누락 | 수신한 envelope.command_id 를 회신에 그대로 |
| `success=true` 인데 실제론 실패 | 디버깅 안 됨 | error_code / message 정확히 채워서 회신 |

---

## 자주 묻는 질문

**Q. 비밀번호를 내가 만들어야 하나?**
A. 아닙니다. 인프라팀이 이미 만들어둔 것을 받기만 하면 됩니다.

**Q. dev 모드에서도 비밀번호 받아야 하나?**
A. 아닙니다. dev 의 로컬 mosquitto 는 익명 허용이라 빈 값으로 동작합니다.

**Q. 핫스팟 IP 가 자주 바뀌어도 괜찮은가?**
A. 네. SSAFY EC2 에 IP 제한이 없어서 어디서 connect 해도 OK. TLS+패스워드 인증으로 보호됩니다.

**Q. dev 에서 모든 게 잘 되는데 prod 에선 connect 실패해요.**
A. 99% 는 (1) 비밀번호 환경변수 안 들어옴, (2) MQTT_HOST/PORT 환경변수가 prod 로 안 fallback, (3) 시계 어긋남. 9단계 트러블슈팅의 prod 섹션 참고.

**Q. 같은 메시지가 두 번 도착할 수 있나?**
A. QoS=1 이라 재전송 시 중복 가능. 백엔드가 idempotent 하게 처리하니 젯슨에서 dedup 안 해도 됨.

**Q. retain 메시지를 써도 되나?**
A. 일단 쓰지 마세요 (백엔드 컨슈머가 retain 가정 안 함). 필요해지면 인프라팀과 협의.

**Q. 데이터 도착 후 백엔드가 무슨 처리를 하나?**
A. 현재는 raw 그대로 Mongo `iot_event_raw` 에 14일 TTL 로 저장. 도메인 처리(trash 상태머신, 플로깅 세션 갱신 등) 는 다음 파일럿에서 연결 예정.

**Q. dev 모드에서 보낸 메시지도 백엔드에 가나?**
A. 아니요. dev 는 로컬 mosquitto 와만 통신, 백엔드 무관. 운영 전환 시점(5단계)에만 백엔드에 데이터 흐름.

**Q. 명령(downlink)도 dev 에서 테스트할 수 있나?**
A. 네. 로컬 mosquitto 가 떠 있으면 다른 터미널에서 `mosquitto_pub` 로 `eco-turtle/robots/{robot_id}/commands` 에 직접 publish 해서 잿슨 핸들러를 테스트할 수 있습니다. 실 prod 에서는 11단계처럼 운영자가 프론트 버튼 누르면 백엔드가 publish.

**Q. command_id 를 잿슨 측에서 새로 발급해도 되나?**
A. 안 됩니다. 백엔드가 발급한 command_id 를 `command_result` 에 **그대로 echo** 해야 매칭됩니다. 잿슨 측 발급 ID 는 message_id 로만 쓰세요.

**Q. 모르는 action 이 오면?**
A. 무시하지 말고 `command_result` 로 `success=false`, `error_code="UNSUPPORTED_ACTION"` 회신. 안 회신하면 백엔드가 timeout 으로 실패 처리 + 운영자 화면에 오류로 보임.

---

## 문의

막히면 무엇이든 **인프라 담당 은태현 (Mattermost 인프라 채널)** 으로:
- 실행한 명령어 / 코드 라인
- 에러 메시지 **전체 텍스트** (스크린샷보다 복사 가능한 텍스트가 디버깅 빠름)
- 시각 (KST)
- dev 모드인지 prod 모드인지

같이 디버깅합니다.
