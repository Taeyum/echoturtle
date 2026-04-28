# speaker manual tests

Bluetooth speaker connection and playback checks live here.

The selected profile is read from `jetson/configs/robot.yaml`.
The speaker MAC, volume, and warmup silence are read from the selected profile under `jetson/configs/robots/`.
Audio files are robot-local assets and should live under `jetson/configs/sounds/`.

Run:

```bash
python3 jetson/tests/manual/speaker/speaker_test.py
```

권장 실행은 일반 사용자 세션이다. Bluetooth/PulseAudio는 사용자 세션 권한과 맞아야 정상 동작한다.
`sudo`로 실행하면 `pactl` 또는 `systemctl --user` 동작이 어긋날 수 있다.

The test connects the configured speaker only when it is not already connected.
Use `--test-sound` to play a short WAV sample after connecting.
The test plays a short silence before the sample so cheaper Bluetooth speakers
do not cut off the beginning of the sound.

To test a specific WAV file:

```bash
python3 jetson/tests/manual/speaker/speaker_test.py --test-sound --sound-path path/to/sound.wav
```
