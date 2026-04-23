# manual tests

사람이 하드웨어 앞에서 직접 상태를 보며 검증하는 수동 시험 스크립트를 두는 디렉터리다.

## Responsibility

- 릴레이, 모터, 서보, 센서가 실제 배선 상태에서 동작하는지 확인한다
- 테스트 절차와 예상 관찰 결과를 각 하위 디렉터리 `README.md`에 기록한다
- GPIO 모드, 핀 매핑, 드라이버 내부 로직은 여기서 중복 구현하지 않는다

## Rules

- 수동 테스트는 `jetson.libs.control` 또는 그 하위 드라이버를 호출만 한다
- 하드웨어 배선의 단일 원본은 `jetson/configs/hardware/pins.py`다
- 운영용 장기 실행 앱은 `jetson/apps/`에 둔다
