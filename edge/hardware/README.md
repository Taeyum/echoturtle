# hardware

## 결론

- `hardware`는 설계 자산을 관리하는 폴더다.
- 기구물, 회로, BOM, CAD 파일을 소프트웨어와 분리해 유지한다.

## 구조

```text
hardware/
  mechanical/
  electrical/
  bom/
  cad/
```

## 메모

- 회로와 기구 수정 이력은 문서나 BOM 변경과 함께 남긴다.
- Jetson이나 MCU 배선 정보는 `electrical/` 또는 별도 배선 문서로 정리한다.
