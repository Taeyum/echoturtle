# firmware

## 결론

- `firmware`는 Jetson이 아닌 MCU에서 실행되는 코드만 담당한다.
- 모터 제어, 센서 읽기, 통신 프로토콜 같은 저수준 기능을 여기에 둔다.

## 구조

```text
firmware/
  stm32_motor/
  stm32_sensor/
  protocol/
```

## 메모

- Jetson 코드와 공용 인터페이스가 있으면 `protocol/`에 메시지 형식과 문서를 정리한다.
- 보드별 프로젝트가 분기되면 MCU 종류 또는 기능 기준으로 디렉터리를 추가한다.
