# apps

운영 중에 계속 띄워두는 Jetson 런타임 프로세스를 두는 디렉터리다.

## Responsibility

- 로봇 제어 서버처럼 장시간 실행되는 프로세스를 둔다
- 하드웨어를 실제로 사용하지만, 배선 검증 로직이나 GPIO 정책은 `libs/`에 의존한다
- 센서/하드웨어 동작 확인용 콘솔과 수동 검증 절차는 `jetson/tests/manual/`에 둔다

## Examples

- `server.py`: 주행/서보 제어 서버
