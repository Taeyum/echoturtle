# 통신 기초: 포트, localhost, mosquitto, Docker

이 문서는 MQTT dev broker를 준비하다가 나온 질문을 기준으로 통신 개념을 정리한다.

핵심 질문:

```text
노트북에도 포트가 있나?
로컬 mosquitto가 1883 포트를 쓴다는 게 무슨 뜻인가?
예전에 MQTT 실습할 때 pub/sub는 어떻게 메시지를 주고받은 건가?
Docker mosquitto와 로컬 mosquitto는 왜 충돌했나?
```

## 1. 노트북에도 포트가 있다

모든 네트워크 통신을 하는 컴퓨터에는 포트가 있다. 노트북, Jetson, 서버 모두 마찬가지다.

IP 주소가 "어느 컴퓨터로 갈지"를 정한다면, 포트는 "그 컴퓨터 안의 어느 프로그램으로 갈지"를 정한다.

```text
IP 주소 = 건물 주소
포트 = 그 건물 안의 방 번호
프로그램 = 그 방에서 기다리는 사람
```

예를 들어 노트북 IP가 `192.168.0.23`이고 MQTT broker가 `1883` 포트에서 기다리고 있으면:

```text
192.168.0.23:1883
```

뜻은:

```text
192.168.0.23 컴퓨터의 1883번 방에 있는 MQTT broker에게 접속
```

## 2. 포트는 프로그램이 열고 기다리는 자리다

어떤 프로그램이 네트워크 요청을 받으려면 특정 포트를 열고 기다린다. 이것을 listen한다고 표현한다.

예를 들어 다음 결과가 있었다.

```text
mosquitto ... TCP localhost:1883 (LISTEN)
```

뜻은:

```text
노트북 안에서 mosquitto 프로그램이 localhost의 1883 포트를 열고 기다리는 중
```

그림으로 보면:

```text
노트북
  1883 포트
    mosquitto broker가 대기 중
```

여기서 `LISTEN`은 "누가 접속하면 받을 준비가 되어 있음"이라는 뜻이다.

## 3. localhost는 내 컴퓨터 자신이다

`localhost`는 "내 컴퓨터 자신"을 뜻한다.

노트북에서:

```text
localhost:1883
```

은:

```text
내 노트북의 1883 포트
```

Jetson에서:

```text
localhost:1883
```

은:

```text
내 Jetson의 1883 포트
```

따라서 Jetson에서 노트북 broker로 접속하려면 `localhost`를 쓰면 안 된다. Jetson 입장에서 `localhost`는 Jetson 자신이기 때문이다.

Jetson에서 노트북 broker로 보내려면:

```bash
export MQTT_HOST=<노트북_IP>
export MQTT_PORT=1883
```

## 4. MQTT 실습 때 pub/sub는 직접 연결된 게 아니다

예전에 노트북에서 MQTT 실습을 할 때 보통 이런 명령을 썼을 수 있다.

터미널 1:

```bash
mosquitto_sub -h localhost -p 1883 -t 'test'
```

터미널 2:

```bash
mosquitto_pub -h localhost -p 1883 -t 'test' -m 'hello'
```

여기서:

```text
localhost = 내 노트북 자신
1883 = 내 노트북 안의 MQTT broker 포트
```

중요한 점은 `mosquitto_pub`과 `mosquitto_sub`가 서로 직접 메시지를 주고받은 것이 아니라는 점이다.

둘 다 `localhost:1883`에 떠 있는 mosquitto broker에 접속했다.

흐름:

```text
mosquitto_sub
  -> localhost:1883 에 접속
  -> "test topic 구독할게"

mosquitto_pub
  -> localhost:1883 에 접속
  -> "test topic에 hello 보낼게"

mosquitto broker
  -> test topic 구독자에게 hello 전달
```

즉 MQTT pub/sub의 중심에는 항상 broker가 있다.

```text
publisher
  -> broker
  -> subscriber
```

## 5. mosquitto는 MQTT broker 프로그램이다

`mosquitto`는 MQTT broker 역할을 하는 서버 프로그램이다.

MQTT broker는 메시지를 중계한다.

```text
publisher가 topic에 메시지를 보냄
broker가 그 topic을 구독 중인 subscriber에게 전달
```

이번 프로젝트에서는 다음처럼 쓴다.

```text
trash_event_bridge
  -> MQTT broker
  -> Backend
```

개발할 때는 백엔드 대신 로컬 mosquitto broker로 먼저 검증한다.

## 6. 1883은 MQTT 기본 포트다

MQTT에서 자주 쓰는 포트:

| 포트 | 의미 |
|---|---|
| `1883` | 일반 MQTT 기본 포트. 암호화 없음 |
| `8883` | MQTT over TLS 기본 포트. 암호화 있음 |

개발에서는 보통 `1883`을 쓴다.

```text
localhost:1883
```

운영에서는 TLS가 켜진 `8883`을 쓴다.

```text
echoturtle.kr:8883
```

## 7. Docker는 컨테이너 실행 도구다

Docker는 프로그램을 컨테이너 안에서 실행하게 해주는 도구다.

Docker로 mosquitto를 띄우면 구조는 이렇게 된다.

```text
노트북
  Docker 컨테이너: dev-mqtt
    mosquitto broker
      컨테이너 내부 1883 포트
```

여기서 중요한 점은 "컨테이너 안의 1883 포트"와 "노트북의 1883 포트"는 그냥 자동으로 같은 것이 아니라는 점이다.

컨테이너 내부 포트를 노트북 밖에서 접근 가능하게 하려면 포트 연결을 해야 한다.

## 8. `-p 1883:1883`은 포트 연결이다

Docker에서 mosquitto를 띄울 때 이런 옵션을 쓴다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 ...
```

여기서:

```text
-p 1883:1883
```

의 뜻은:

```text
노트북의 1883 포트
  -> Docker 컨테이너 안의 1883 포트
```

즉:

```text
localhost:1883
  -> Docker가 받아서
  -> dev-mqtt 컨테이너 내부 1883
  -> mosquitto broker
```

왼쪽은 호스트 포트, 오른쪽은 컨테이너 포트다.

```text
-p <호스트 포트>:<컨테이너 포트>
```

예:

```text
-p 1884:1883
```

이라면:

```text
노트북의 1884 포트
  -> 컨테이너 안의 1883 포트
```

이 경우 접속은 `localhost:1884`로 해야 한다.

## 9. 왜 포트 충돌이 났나?

이미 노트북 OS의 mosquitto가 1883을 사용 중이었다.

```text
OS mosquitto
  -> 노트북 1883 포트 사용 중
```

그런데 Docker mosquitto도 같은 노트북 1883 포트를 쓰려고 했다.

```text
Docker mosquitto
  -> 노트북 1883 포트를 컨테이너에 연결하고 싶음
```

한 포트는 한 프로그램만 사용할 수 있다.

그래서 충돌이 났다.

```text
OS mosquitto: 나 1883 쓸게
Docker: 나도 1883 쓸게
결과: address already in use
```

에러:

```text
failed to bind host port 0.0.0.0:1883/tcp: address already in use
```

뜻:

```text
호스트의 1883 포트를 열려고 했는데 이미 사용 중이다
```

## 10. 누가 포트를 쓰는지 확인하는 방법

```bash
sudo lsof -i :1883
```

예:

```text
COMMAND      PID      USER   FD   TYPE  DEVICE SIZE/OFF NODE NAME
mosquitto 354517 mosquitto    5u  IPv4 2521055      0t0  TCP localhost:1883 (LISTEN)
```

해석:

```text
COMMAND=mosquitto
  mosquitto 프로그램이 사용 중

TCP localhost:1883 (LISTEN)
  localhost의 1883 포트에서 접속을 기다리는 중
```

## 11. OS mosquitto와 Docker mosquitto의 차이

| 이름 | 의미 |
|---|---|
| OS mosquitto | 노트북 OS에 직접 설치된 broker |
| Docker mosquitto | Docker 컨테이너 안에서 실행되는 broker |
| mosquitto-clients | `mosquitto_pub`, `mosquitto_sub` 테스트 명령어 |
| Docker | 컨테이너 실행 도구 |
| eclipse-mosquitto | Docker로 사용하는 mosquitto 이미지 |

프로젝트에서는 dev broker를 Docker 방식으로 통일하는 것이 관리하기 쉽다.

추천:

```text
OS mosquitto broker
  삭제 또는 중지

mosquitto-clients
  유지

Docker eclipse-mosquitto
  dev broker로 사용
```

OS mosquitto를 끄려면:

```bash
sudo systemctl stop mosquitto
sudo systemctl disable mosquitto
```

삭제하려면:

```bash
sudo apt remove -y mosquitto
```

CLI 도구는 유지:

```bash
sudo apt install -y mosquitto-clients
```

## 12. Docker 상태 읽기

```bash
docker ps
```

정상 예:

```text
CONTAINER ID   IMAGE                   STATUS              PORTS                                         NAMES
c41e4b94a8dc   eclipse-mosquitto:2.0   Up About a minute   0.0.0.0:1883->1883/tcp, [::]:1883->1883/tcp   dev-mqtt
```

해석:

```text
Up About a minute
  컨테이너가 약 1분 전부터 실행 중

0.0.0.0:1883->1883/tcp
  노트북의 1883 포트가 컨테이너의 1883 포트로 연결됨

dev-mqtt
  컨테이너 이름
```

`0.0.0.0`은 모든 네트워크 인터페이스에서 요청을 받겠다는 뜻이다.

즉 노트북이 같은 Wi-Fi에서 `192.168.0.23`을 가지고 있다면, Jetson은 다음 주소로 접근할 수 있다.

```text
192.168.0.23:1883
```

## 13. pub/sub round-trip 확인

subscribe 창:

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

다른 터미널에서 publish:

```bash
docker exec dev-mqtt mosquitto_pub -t 'eco-turtle/test' -m 'hello'
```

subscribe 창에 다음이 뜨면 성공이다.

```text
eco-turtle/test hello
```

이때 흐름은 다음과 같다.

```text
mosquitto_sub
  -> dev-mqtt 컨테이너 안 broker에 접속
  -> eco-turtle/# 구독

mosquitto_pub
  -> dev-mqtt 컨테이너 안 broker에 접속
  -> eco-turtle/test 에 hello 발행

broker
  -> eco-turtle/# 구독자에게 hello 전달
```

## 14. dev-mqtt 실행 명령어 해석

dev broker를 띄울 때 사용하는 명령어는 다음과 같다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

각 부분의 의미:

| 부분 | 의미 |
|---|---|
| `docker run` | 새 컨테이너를 만들고 실행 |
| `-d` | detached mode. 백그라운드에서 실행 |
| `--name dev-mqtt` | 컨테이너 이름을 `dev-mqtt`로 지정 |
| `-p 1883:1883` | 호스트 1883 포트를 컨테이너 1883 포트에 연결 |
| `eclipse-mosquitto:2.0` | 사용할 Docker 이미지. mosquitto MQTT broker |
| `\` | 명령어를 다음 줄로 이어쓰기 |
| `sh -c '...'` | 컨테이너 안에서 shell 명령 실행 |
| `printf ... > /mosquitto/config/mosquitto.conf` | mosquitto 설정 파일을 즉석에서 생성 |
| `listener 1883` | mosquitto가 1883 포트에서 접속을 받게 함 |
| `allow_anonymous true` | dev 테스트용으로 로그인 없이 접속 허용 |
| `&&` | 앞 명령이 성공하면 다음 명령 실행 |
| `mosquitto -c /mosquitto/config/mosquitto.conf` | 방금 만든 설정 파일로 mosquitto broker 실행 |

한 줄로 말하면:

```text
eclipse-mosquitto 컨테이너를 dev-mqtt라는 이름으로 만들고,
호스트 1883 포트를 컨테이너 1883 포트에 연결한 뒤,
익명 접속 허용 설정으로 mosquitto broker를 실행한다.
```

`listener 1883`, `allow_anonymous true`를 직접 넣는 이유는 mosquitto 2.x에서 기본 설정만으로는 외부 접속이나 익명 접속이 막힐 수 있기 때문이다. dev 테스트에서는 인증 없이 빠르게 확인하려고 명시적으로 허용한다.

## 15. `docker exec`란?

`docker exec`는 이미 실행 중인 컨테이너 안에서 명령어를 실행하는 Docker 명령이다.

`docker run`과 `docker exec`는 다르다.

| 명령 | 의미 |
|---|---|
| `docker run` | 새 컨테이너를 만들고 실행 |
| `docker exec` | 이미 실행 중인 컨테이너 안에서 추가 명령 실행 |

예를 들어 `dev-mqtt` 컨테이너는 이미 mosquitto broker를 실행 중이다. 그 안에서 테스트용 `mosquitto_sub`를 실행하려면 `docker exec`를 쓴다.

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

각 부분의 의미:

| 부분 | 의미 |
|---|---|
| `docker exec` | 실행 중인 컨테이너 안에서 명령 실행 |
| `-i` | interactive. 표준입력을 열어둠 |
| `-t` | TTY 할당. 터미널처럼 보이게 함 |
| `-it` | `-i`와 `-t`를 합친 Docker 옵션 |
| `dev-mqtt` | 명령을 실행할 컨테이너 이름 |
| `mosquitto_sub` | MQTT subscribe 명령어 |
| `-t 'eco-turtle/#'` | 구독할 MQTT topic 지정 |
| `-v` | topic과 payload를 함께 출력 |

주의할 점은 `-t`가 두 번 나오지만 소속이 다르다는 것이다.

```text
docker exec -it ...
            ^^ Docker의 TTY 옵션

mosquitto_sub -t 'eco-turtle/#'
              ^^ mosquitto_sub의 topic 옵션
```

publish 테스트도 컨테이너 안에서 실행할 수 있다.

```bash
docker exec dev-mqtt mosquitto_pub -t 'eco-turtle/test' -m 'hello'
```

여기서는 오래 붙어 있는 터미널이 필요 없으므로 `-it` 없이 실행해도 된다.

## 16. 핵심 정리

| 개념 | 의미 |
|---|---|
| 포트 | 컴퓨터 안에서 네트워크 프로그램을 구분하는 번호 |
| `localhost` | 내 컴퓨터 자신 |
| `1883` | 일반 MQTT 기본 포트 |
| `8883` | TLS MQTT 기본 포트 |
| `mosquitto` | MQTT broker 프로그램 |
| `mosquitto_pub` | MQTT 메시지를 보내는 테스트 도구 |
| `mosquitto_sub` | MQTT 메시지를 구독하는 테스트 도구 |
| Docker | 컨테이너 실행 도구 |
| `-p 1883:1883` | 호스트 1883 포트를 컨테이너 1883 포트에 연결 |
| `docker run` | 새 컨테이너를 만들고 실행 |
| `docker exec` | 실행 중인 컨테이너 안에서 명령 실행 |
| `address already in use` | 해당 포트를 이미 다른 프로그램이 사용 중 |

한 줄로 정리:

```text
노트북에도 포트가 있고, MQTT 실습 때 pub/sub는 노트북의 1883 포트에 떠 있던 mosquitto broker를 통해 메시지를 주고받은 것이다.
```
