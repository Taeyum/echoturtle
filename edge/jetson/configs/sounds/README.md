# 음원 자산

활성 로봇 설정에서 사용할 로컬 음원 파일을 여기에 둔다. 폴더 이름이 곧 sound action 이름이 된다.

예를 들어 `sounds/discovery/*.wav`를 두면 서버에서 `play_action("discovery")`를 실행할 때
그 폴더 안의 wav 중 하나가 랜덤으로 재생된다.

Expected layout:

```text
sounds/
  discovery/
  greeting/
  success/
  warning/
```

음원 파일은 의도적으로 git 추적에서 제외한다. `sounds.yaml`은 폴더 자동 발견으로 충분하지 않은
예외 상황, 고정 순서, 호환 alias가 필요할 때만 사용한다.
