# Echo Turtle Mosquitto MQTT 브로커

`echoturtle-mosquitto-prod` 컨테이너의 운영/개발 가이드. compose 파일은 [`../docker-compose.prod.yml`](../docker-compose.prod.yml) 참고.

## Listener 구성

| 포트 | 역할 | 외부 노출 | 비고 |
|---|---|---|---|
| `1883` | compose 네트워크 내부 통신 (app → mosquitto) | ❌ (expose 만) | 평문, 인증 필수 |
| `8883` | 외부 디바이스 TLS 접속 (젯슨, 임베디드 등) | ✅ `ports: 8883:8883` | Let's Encrypt `echoturtle.kr` 인증서 |

두 listener 모두 동일한 `password_file` 을 공유하며 username/password 는 `.env-prod` 의 `IOT_MQTT_USERNAME` / `IOT_MQTT_PASSWORD` 와 같다.

## 인증서

- 원본: `/etc/letsencrypt/live/echoturtle.kr/{fullchain,privkey}.pem` (Let's Encrypt, nginx 와 공유)
- 컨테이너 마운트: `./mosquitto/certs/` → `/mosquitto/certs/`
- 권한: `uid=1883 gid=1883`, fullchain 0644, privkey 0640
- gitignore: `mosquitto/certs/` 전체 (인증서/키 절대 커밋 금지)

### 갱신 자동화

certbot 의 deploy hook 으로 인증서 갱신 시 자동으로 mosquitto 에 반영된다.

```bash
# 설치 (한 번)
sudo ln -sf $(pwd)/scripts/letsencrypt-mosquitto-deploy.sh \
            /etc/letsencrypt/renewal-hooks/deploy/mosquitto.sh
```

훅 동작:
1. 갱신된 도메인이 `echoturtle.kr` 일 때만 동작 (다른 도메인은 조용히 종료)
2. `fullchain.pem` / `privkey.pem` 을 `mosquitto/certs/` 로 deref 복사
3. 권한 1883:1883 + 0644/0640 적용
4. `docker restart echoturtle-mosquitto-prod` 로 mosquitto 재기동 (TLS 인증서 reload)

수동 갱신 시뮬레이션:
```bash
sudo RENEWED_LINEAGE=/etc/letsencrypt/live/echoturtle.kr \
     /etc/letsencrypt/renewal-hooks/deploy/mosquitto.sh
```

## 클라이언트 연결 예시

### 호스트 (Node-A) 에서 로컬 검증 — TLS

```bash
PASS=$(grep '^IOT_MQTT_PASSWORD=' ../.env-prod | cut -d= -f2)
mosquitto_pub -h echoturtle.kr -p 8883 \
  -u iot-server -P "$PASS" \
  -t 'eco-turtle/robots/turtle_small_001/events' \
  -m '{"message_id":"msg_test_001","type":"heartbeat","timestamp":"2026-05-15T13:00:00+09:00","data":{}}' \
  --tls-version tlsv1.2 -q 1
```

### 젯슨 (Python paho-mqtt) — TLS

```python
import paho.mqtt.client as mqtt
import ssl, json
from datetime import datetime, timezone, timedelta

KST = timezone(timedelta(hours=9))
ROBOT_ID = "turtle_small_001"

client = mqtt.Client(client_id=f"jetson-{ROBOT_ID}", protocol=mqtt.MQTTv5)
client.username_pw_set("iot-server", "<.env-prod 의 IOT_MQTT_PASSWORD 값>")
client.tls_set(tls_version=ssl.PROTOCOL_TLSv1_2)
client.connect("echoturtle.kr", 8883, keepalive=60)
client.loop_start()

payload = {
    "message_id": f"msg_{datetime.now(KST).strftime('%Y%m%d_%H%M%S')}",
    "type": "trash_detected",
    "robot_id": ROBOT_ID,
    "robot_name": "작은 거북이",
    "timestamp": datetime.now(KST).isoformat(timespec="seconds"),
    "data": {
        "trash_id": "trash_0001",
        "plogging_id": "plogging_20260515_001",
        "trash_type": "CIGARETTE_BUTT",
        "cleaning_method": "SUCTION",
        "confidence": 0.92,
        "position": {"x": 1.8, "y": 3.9, "z": 0}
    }
}
client.publish(f"eco-turtle/robots/{ROBOT_ID}/events", json.dumps(payload), qos=1)
client.loop_stop()
client.disconnect()
```

설치:
```bash
pip3 install paho-mqtt
```

CA 인증서 별도 지정 불필요 — 젯슨의 시스템 CA bundle 이 Let's Encrypt 를 신뢰함.

## 네트워크 전제

- 호스트 `Node-A` 의 UFW 에 `8883/tcp ALLOW` 가 들어가 있어야 함
- AWS 보안그룹 `turtle-sg` 의 inbound 에 `8883/tcp` 가 **젯슨의 외부 IP** 만 허용으로 추가돼 있어야 함
  - 동적 IP (핫스팟) 일 경우 갈아끼울 때마다 콘솔에서 Source 갱신 필요
  - 디버깅용으로 임시 `0.0.0.0/0` 도 가능하나, 보안상 핫스팟 IP 고정 권장

## 트러블슈팅

| 증상 | 원인/조치 |
|---|---|
| `Connection refused (113)` | UFW 또는 AWS SG 가 8883 못 열림. `sudo ufw status` 와 SG inbound 확인 |
| TLS handshake 실패: `certificate verify failed` | 클라이언트가 hostname 검증을 하는데 SNI/CN 가 `echoturtle.kr` 인지 확인. IP 직접 접속은 실패함 |
| `Not authorized` | username/password 미스매치. `.env-prod` 의 `IOT_MQTT_PASSWORD` 와 `mosquitto/passwd` 동기화 확인 |
| 갱신 후 TLS 끊김 | renewal-hooks 동작 여부 확인: `sudo journalctl -t letsencrypt-mosquitto -n 20` |
