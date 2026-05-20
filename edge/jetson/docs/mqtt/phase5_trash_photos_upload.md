# Phase 5: Trash Photo Upload

날짜: 2026-05-19  
범위: Jetson ROS2 workspace, MQTT bridge, Backend presigned upload API  
패키지: `trashbot_mqtt_bridge`, `trashbot_perception`

## 목표

Phase 5의 목표는 `trash_detected` MQTT 이벤트에 쓰레기 사진 URL을 포함하는 것이다.

현재 Jetson이 보내는 `trash_detected`는 메타데이터만 포함한다.

```json
{
  "trash_id": "trash_test_0001",
  "plogging_id": "plogging_test_001",
  "class_id": 1,
  "class_name": "bottle_cap",
  "cleaning_method": "SUCTION",
  "confidence": 0.91,
  "position": {
    "frame_id": "map",
    "x": 1.2,
    "y": 3.4,
    "z": 0,
    "unit": "m"
  },
  "observedAt": "2026-05-20T15:10:32+09:00"
}
```

Phase 5 이후에는 아래처럼 `image_url`이 추가되는 것을 목표로 한다.

```json
{
  "trash_id": "trash_test_0001",
  "plogging_id": "plogging_test_001",
  "class_id": 1,
  "class_name": "bottle_cap",
  "cleaning_method": "SUCTION",
  "confidence": 0.91,
  "position": {
    "frame_id": "map",
    "x": 1.2,
    "y": 3.4,
    "z": 0,
    "unit": "m"
  },
  "observedAt": "2026-05-20T15:10:32+09:00",
  "image_url": "https://echoturtle.kr/api/v1/iot/media/binary?key=iot%2Ftrash%2FTURTLE-001%2F..."
}
```

이미지 바이너리는 MQTT payload에 직접 넣지 않는다. 이미지는 S3에 업로드하고, MQTT에는 백엔드 relay URL인 `image_url`만 넣는다.

## 참조 문서

| 문서 | 확인할 내용 |
|---|---|
| `JETSON_MQTT_HANDOFF_v2.md` | 9단계 사진 업로드 절차, presigned API, 트러블슈팅 |
| `message_schema.md` | `trash_detected.data.image_url` 예시 |
| `phase2_trash_event_bridge.md` | `/confirmed_trash` -> `trash_detected` 기존 흐름 |
| `AI_Pipeline_Launch_Guide.md` | 실제 RealSense/YOLO pipeline 실행 방법 |

## 왜 이 작업이 필요한가

인프라팀 확인 결과, 현재 Jetson이 보낸 `trash_detected` envelope에는 `image_url`이 없다.

또한 nginx access 로그에서 Jetson IP의 presigned API 호출이 없었다.

```text
/api/v1/iot/media/presigned 호출:
  Jetson IP: 0건

결론:
  presigned 발급 -> S3 PUT -> image_url 포함 흐름이 아직 구현되지 않음
```

따라서 Phase 5에서는 Jetson 쪽에서 실제로 아래 9단계 흐름을 타도록 구현한다.

```text
1. 쓰레기 탐지/확정 시점의 이미지 확보
2. Backend presigned URL 발급 요청
3. S3 presigned PUT URL로 이미지 업로드
4. 응답의 image_url을 trash_detected payload에 포함
5. MQTT events topic으로 trash_detected publish
```

## 전체 흐름

```text
RealSense RGB image
  -> realsense_3d_publisher
  -> /detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_snapshot_recorder
  -> /trash_snapshots
  -> trash_snapshot_event_bridge
      -> service_crop_path 이미지 읽기
      -> POST /api/v1/iot/media/presigned
      -> S3 PUT upload_url
      -> trash_detected.data.image_url 추가
  -> MQTT eco-turtle/robots/{robot_id}/events
  -> Backend
```

핵심은 `trash_snapshot_event_bridge`가 MQTT publish를 하기 전에 `image_url`을 확보하는 것이다.

기존 Phase 2의 `trash_event_bridge`는 `/confirmed_trash`를 바로 MQTT로 보내는 경로다. Phase 5에서는 이미지 업로드가 끝난 뒤 publish해야 하므로 `/trash_snapshots`를 입력으로 쓰는 별도 bridge를 둔다.

```text
trash_event_bridge:
  /confirmed_trash -> MQTT trash_detected
  image_url 없음

trash_snapshot_event_bridge:
  /trash_snapshots -> S3 upload -> MQTT trash_detected
  image_url 포함 가능
```

운영에서 두 bridge를 동시에 켜면 같은 `trash_id`가 중복 전송될 수 있다. 사진 포함 이벤트를 사용할 때는 `trash_snapshot_event_bridge`만 켠다.

## Backend presigned API

### 요청

```text
POST https://echoturtle.kr/api/v1/iot/media/presigned
```

Headers:

```text
X-IoT-API-Key: <env IOT_API_KEY>
Content-Type: application/json
Origin: https://echoturtle.kr
```

Body:

```json
{
  "robot_id": "TURTLE-001",
  "content_type": "image/jpeg"
}
```

### 응답

```json
{
  "upload_url": "https://echoturtle-msa-media.s3.ap-northeast-2.amazonaws.com/iot/trash/TURTLE-001/....jpg?X-Amz-Algorithm=...",
  "image_url": "https://echoturtle.kr/api/v1/iot/media/binary?key=iot%2Ftrash%2FTURTLE-001%2F....jpg",
  "object_key": "iot/trash/TURTLE-001/....jpg",
  "expires_in": 3600
}
```

사용 규칙:

| 값 | 사용처 |
|---|---|
| `upload_url` | Jetson이 S3에 이미지 binary를 PUT할 때만 사용 |
| `image_url` | MQTT `trash_detected.data.image_url`에 넣는 값 |
| `object_key` | 디버깅/로그용. Jetson이 임의 수정하지 않음 |
| `expires_in` | `upload_url` 유효시간. 인프라 기준 3600초 |

주의:

```text
image_url은 S3 직접 URL이 아니다.
image_url은 백엔드 relay URL이다.
MQTT에는 upload_url을 넣지 않는다.
```

### S3 저장 위치

인프라팀 기준 저장 위치:

```text
bucket: echoturtle-msa-media
key: iot/trash/{robot_id}/{filename}
예시: iot/trash/TURTLE-001/111xxx.jpg
```

Jetson은 bucket/key를 직접 조합하지 않고, 백엔드 presigned 응답의 `upload_url`로 PUT만 수행한다.

따라서 `iot/trash/...` 경로는 백엔드가 presigned URL을 발급할 때 결정한다. Jetson은 응답에 포함된 `object_key`를 로그/디버깅용으로만 기록한다.

주의:

```text
현재 Jetson이 업로드하는 파일은 JPEG이다.
따라서 content_type=image/jpeg, 파일 확장자는 .jpg 권장.
인프라 기준으로 image/jpeg를 허용하며, .jpg 확장자는 백엔드가 자동으로 붙인다.
```

현재 Phase 5 구현은 JPEG 업로드 기준이다.

확인 필요:

| 항목 | 확인 내용 |
|---|---|
| `robot_id` | MSA 등록값 `TURTLE-001` 또는 `TURTLE-002`를 쓰는지 |
| 확장자 | JPEG 업로드 시 `.jpg` key가 자동 발급되는지 |
| 조회 URL | `image_url`이 `iot/trash/...` object를 relay해서 보여주는지 |

## 환경변수

Phase 5에서는 기존 MQTT 환경변수에 HTTP 업로드용 환경변수가 추가된다.

| 환경변수 | 예시 | 설명 |
|---|---|---|
| `BACKEND_BASE_URL` | `https://echoturtle.kr` | presigned API base URL |
| `IOT_API_KEY` | 인프라팀 DM 전달 | presigned API 인증 key |
| `TRASH_PHOTO_UPLOAD_ENABLED` | `true` / `false` | 사진 업로드 기능 on/off |
| `TRASH_PHOTO_CONTENT_TYPE` | `image/jpeg` | 업로드 이미지 content type |
| `TRASH_PHOTO_REQUEST_TIMEOUT` | `5.0` | presigned 요청 timeout |
| `TRASH_PHOTO_UPLOAD_TIMEOUT` | `15.0` | S3 PUT timeout |

`IOT_API_KEY`는 코드, 문서, Git, Docker image에 저장하지 않는다.

터미널에서 입력할 때:

```bash
cp /home/jetson/S14P31C205/edge/jetson/.env.mqtt.example \
  /home/jetson/S14P31C205/edge/jetson/.env.mqtt.local

vi /home/jetson/S14P31C205/edge/jetson/.env.mqtt.local
```

실행 전 source:

```bash
set -a
source /home/jetson/S14P31C205/edge/jetson/.env.mqtt.local
set +a

test -n "$IOT_API_KEY" && echo "IOT_API_KEY set"
echo $BACKEND_BASE_URL
echo $TRASH_PHOTO_UPLOAD_ENABLED
```

실제 비밀값이 들어가는 `.env.mqtt.local`은 Git에 커밋하지 않는다. 공유용 예시는 `.env.mqtt.example`만 사용한다.

## 구현 방향

### 1. HTTP 업로드 모듈 추가

예상 파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/media_uploader.py
```

역할:

```text
IOT_API_KEY 읽기
presigned URL 요청
S3 PUT 업로드
image_url 반환
timeout / HTTP error / S3 error 로그에 남기기
```

예상 클래스:

```python
class MediaUploader:
    def upload_jpeg(self, robot_id: str, jpeg_bytes: bytes) -> str:
        ...
```

구현은 Python 표준 라이브러리 `urllib.request`를 사용한다. 새 Python package 의존성을 늘리지 않기 위함이다.

### 2. 이미지 snapshot 확보

현재 `trash_event_bridge`는 `/confirmed_trash`만 구독한다. `/confirmed_trash`에는 이미지가 없다.

5.2C 이후에는 `trash_snapshot_recorder`가 `/trash_snapshots` metadata를 발행한다. 이 metadata에는 서비스용 crop 경로가 포함된다.

입력 topic:

```text
/trash_snapshots
```

metadata 예:

```json
{
  "trash_id": "trash_20260520_duri_000001",
  "trash_type": "PLASTIC_BOTTLE",
  "confidence": 0.41,
  "position": {"x": 0.01, "y": 0.17, "z": 0.87},
  "service_crop_path": "/tmp/trashbot_snapshots/..._service_crop.jpg",
  "debug_image_path": "/tmp/trashbot_snapshots/....jpg"
}
```

`/trash_snapshots` 내부 metadata는 perception 쪽 기존 값인 `trash_type`을 유지한다. MQTT publish 시점에 `trash_snapshot_event_bridge`가 백엔드 wire-format인 `class_id`, `class_name`으로 변환한다.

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

업로드 이미지 선택 우선순위:

```text
1. service_crop_path
2. debug_image_path
3. 둘 다 없으면 image_url 없이 MQTT publish
```

`debug_annotated_crop_path`는 bbox/class/confidence가 그려진 검수용 이미지이므로 서비스 표시용 업로드에는 사용하지 않는다.

### 3. bridge 노드 추가

추가 파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/trash_snapshot_event_bridge.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/trash_snapshot_event_bridge.launch.py
```

역할:

```text
/trash_snapshots JSON 파싱
service_crop_path JPEG bytes 읽기
presigned upload
trash_detected payload 생성
MQTT publish
trash_id 중복 publish 방지
```

### 4. JPEG bytes 확보

5.2C에서 이미 JPEG 파일이 저장되므로 Phase 5 bridge는 OpenCV encode를 다시 하지 않는다.

```text
service_crop_path
  -> Path.read_bytes()
  -> presigned upload
```

JPEG 품질과 crop 크기는 perception 쪽 launch argument가 담당한다.

```text
snapshot_jpeg_quality
snapshot_output_image_size
snapshot_crop_margin_ratio
snapshot_min_crop_size
```

### 5. `trash_detected_payload` 확장

현재 `trash_detected_payload()`는 아래 필드만 넣는다.

```text
trash_id
plogging_id
class_id
class_name
cleaning_method
confidence
position
```

Phase 5에서는 `position.frame_id`, `position.unit`, 필수 필드 `observedAt`, 선택 필드 `image_url`을 포함할 수 있게 한다.

```python
def trash_detected_payload(..., image_url: str | None = None):
    data = {...}
    data["observedAt"] = now_iso()
    if image_url:
        data["image_url"] = image_url
```

업로드 실패 시 정책에 따라 `image_url` 없이 publish할 수 있다.

## 실패 정책

사진 업로드는 중요하지만, 쓰레기 탐지 이벤트 자체를 막으면 안 된다.

권장 정책:

| 상황 | 동작 |
|---|---|
| `TRASH_PHOTO_UPLOAD_ENABLED=false` | 기존처럼 `image_url` 없이 publish |
| `IOT_API_KEY` 없음 | 경고 로그 후 `image_url` 없이 publish |
| presigned 요청 실패 | 경고 로그 후 `image_url` 없이 publish |
| S3 PUT 실패 | 경고 로그 후 `image_url` 없이 publish |
| JPEG encode 실패 | 경고 로그 후 `image_url` 없이 publish |
| 업로드 성공 | `image_url` 포함 publish |

즉 `trash_detected` publish는 best-effort 이미지 업로드와 분리한다.

```text
metadata event:
  반드시 보냄

image_url:
  가능하면 붙임
  실패해도 event는 보냄
```

이 정책을 쓰면 BE는 `image_url`이 있을 때만 사진을 표시하고, 없으면 기존 메타데이터 이벤트로 처리하면 된다.

## 로그 기준

성공 로그 예:

```text
trash photo presigned 발급 성공: object_key=iot/trash/TURTLE-001/...
trash photo upload 성공: image_url=https://echoturtle.kr/api/v1/iot/media/binary?key=...
trash_detected publish: message_id=msg_... trash_id=trash_... type=PLASTIC_BOTTLE conf=0.910 image_url=yes mid=1
```

실패 로그 예:

```text
trash photo upload 비활성화: TRASH_PHOTO_UPLOAD_ENABLED=false
trash photo upload 실패: presigned 401 missing X-IoT-API-Key
trash photo upload 실패: S3 PUT 403 SignatureDoesNotMatch
trash_detected publish: message_id=msg_... trash_id=trash_... type=PLASTIC_BOTTLE conf=0.910 image_url=no mid=1
```

## 테스트 계획

### 1. 모듈 단독 테스트

목표:

```text
JPEG 파일 또는 dummy jpeg bytes로 presigned -> S3 PUT -> image_url 반환 확인
```

예상 명령:

```bash
export BACKEND_BASE_URL=https://echoturtle.kr
read -sp "IOT_API_KEY: " IOT_API_KEY
export IOT_API_KEY
echo

python3 -m trashbot_mqtt_bridge.media_uploader_test \
  --image /tmp/test_trash.jpg \
  --robot-id TURTLE-001
```

단독 테스트용 script는 실제 구현 때 결정한다.

### 2. mock `/trash_snapshots` 테스트

목표:

```text
기존 JPEG 파일 경로로 /trash_snapshots mock 발행
trash_snapshot_event_bridge가 image_url 포함 trash_detected publish
```

확인:

```text
trash_snapshot_event_bridge 로그에 image_url=yes
BE/Infra nginx access 로그에 /api/v1/iot/media/presigned 호출
BE/Infra 수신 payload에 data.image_url 존재
image_url GET 시 이미지 표시
```

### 3. 실제 RealSense/YOLO pipeline 테스트

목표:

```text
RealSense -> YOLO -> /confirmed_trash -> /trash_snapshots -> image upload -> MQTT trash_detected
```

실행 흐름:

```bash
ros2 launch realsense2_camera rs_launch.py ...
ros2 launch trashbot_perception ai_pipeline.launch.py ...
ros2 launch trashbot_mqtt_bridge trash_snapshot_event_bridge.launch.py
```

확인:

```text
trash_detected payload:
  data.image_url 존재

Infra:
  Jetson IP에서 /api/v1/iot/media/presigned 호출 확인
  S3 object 생성 확인
  BE 수신 envelope 확인
```

## 인프라팀 확인 요청 문구

업로드 성공 후:

```text
🐢 trash_detected 사진 업로드 포함해서 발행했습니다.
message_id=msg_...
trash_id=trash_...
class_id=4
class_name=plastic_bottle
image_url 포함되어 있는지 확인 부탁드립니다.

추가로 Jetson IP에서
/api/v1/iot/media/presigned 호출이 찍혔는지,
S3 PUT 후 image_url GET이 정상인지도 확인 부탁드립니다.
```

업로드 실패 시:

```text
🐢 trash_detected는 발행됐지만 image_url이 없습니다.
Jetson 로그상 presigned/S3 PUT 단계에서 실패했습니다.
에러 로그: ...
```

## 구현 체크리스트

- [x] `.env.mqtt.example` 추가
- [x] `media_uploader.py` 추가
- [x] `BACKEND_BASE_URL`, `IOT_API_KEY`, `TRASH_PHOTO_UPLOAD_ENABLED` 환경변수 처리
- [x] `/trash_snapshots` 기반 `trash_snapshot_event_bridge` 추가
- [x] service crop JPEG bytes 읽기 구현
- [x] presigned 요청 구현
- [x] S3 PUT 구현
- [x] `trash_detected_payload(..., image_url=...)` 확장
- [x] `trash_detected.data.observedAt` ISO-8601 KST 필드 추가
- [x] 업로드 실패 시 `image_url` 없이 publish하는 fallback 구현
- [x] 로그에 `image_url=yes/no` 표시
- [ ] 실제 broker + BE/Infra 수신 확인

## 다음 Phase와의 관계

Phase 5는 `trash_detected` 이벤트의 품질을 높이는 작업이다.

```text
Phase 2:
  trash_detected 메타데이터 publish

Phase 5:
  trash_detected에 image_url 추가

이후:
  trash_status_update, 실제 청소 task coordinator, Nav2 연동 고도화
```

사진 업로드는 청소 동작 자체와 독립적이다. 따라서 S3 업로드가 실패해도 로봇의 자율주행/탐지/청소 판단은 계속 진행되어야 한다.
