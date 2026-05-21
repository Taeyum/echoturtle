# 스피커 수동 테스트

Bluetooth speaker 연결과 재생 확인 절차를 이곳에 둔다.

선택된 profile은 `jetson/configs/robot.yaml`에서 읽는다.
speaker MAC, volume, warmup silence는 `jetson/configs/robots/` 아래 선택된 profile에서 읽는다.
audio file은 robot-local asset으로 보고 `jetson/configs/sounds/` 아래에 둔다.

실행:

```bash
python3 jetson/tests/manual/speaker/speaker_test.py
```

권장 실행은 일반 사용자 세션이다. Bluetooth/PulseAudio는 사용자 세션 권한과 맞아야 정상 동작한다.
`sudo`로 실행하면 `pactl` 또는 `systemctl --user` 동작이 어긋날 수 있다.

테스트는 설정된 speaker가 아직 연결되어 있지 않을 때만 연결한다.
연결 뒤 짧은 WAV sample을 재생하려면 `--test-sound`를 사용한다.
저가형 Bluetooth speaker가 소리 앞부분을 잘라먹지 않도록 sample 전에 짧은 무음을 먼저 재생한다.

특정 WAV 파일을 테스트하려면 아래처럼 실행한다.

```bash
python3 jetson/tests/manual/speaker/speaker_test.py --test-sound --sound-path path/to/sound.wav
```
