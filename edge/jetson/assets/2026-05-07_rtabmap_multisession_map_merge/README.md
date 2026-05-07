# 2026-05-07 RTAB-Map Multi-Session Map Merge Result

## 목적

`S14P31C205-681` 작업 결과로, Mari Gazebo 반복 주행에서 생성한 RTAB-Map DB를 재처리한 뒤 `databaseViewer`에서 세션 결과를 확인한 캡처와 비교 내용을 정리한다.

## 산출물

| 파일 | 내용 |
| --- | --- |
| `02_mari_multisession_merged_database_viewer.png` | `mari_multisession_merged.db`를 `rtabmap-databaseViewer`로 열어 세션 노드와 지도 결과를 확인한 화면 |

## 검증 입력

| 항목 | 값 |
| --- | --- |
| 입력 DB | `~/.ros/rtabmap/mari_multisession.db` |
| 출력 DB | `~/.ros/rtabmap/mari_multisession_merged.db` |
| 검증 스크립트 | `edge/jetson/scripts/rtabmap_multisession_merge_verify.sh` |
| 로컬 리포트 | `~/.ros/rtabmap/mari_multisession_merged_merge_report/` |

## 비교 결과

| 항목 | 입력 DB | merged DB | 해석 |
| --- | --- | --- | --- |
| Sessions | 3 | 3 | 세션 정보 유지 |
| LTM nodes | 622 | 622 | 노드 수 유지 |
| Words | 373 | 376 | 재처리 후 단어 정보 갱신 |
| Global graph | 622 poses / 756 links | 622 poses / 756 links | graph 구조 유지 |
| Optimized graph | 51 poses | 51 poses | 최적화 결과 유지 |
| Maps in graph | 2/3 [0(33), 2(18)] | 2/3 [0(33), 2(18)] | map graph 구성 유지 |
| GlobalClosure | 1 | 1 | 세션 연결 후보 존재 |
| DB size | 145 MB | 146 MB | merged DB 생성 확인 |

## 판단

- merged DB가 생성되었고 입력 DB 대비 세션 수와 graph 구조가 유지되었다.
- `databaseViewer`에서 세션 노드와 지도 정보가 함께 표시되는 것을 확인했다.
- 이 결과는 RTAB-Map DB 레벨에서 세션 재사용과 재처리 절차가 동작한다는 1차 근거로 사용한다.
- 실제 야외 멀티세션 품질은 반복 물체, 조명 변화, 시작 위치 차이에 따른 loop closure 안정성을 별도로 검증해야 한다.

## 커밋 제외 항목

- `~/.ros/rtabmap/*.db`: 로컬에서 생성되는 대용량 DB 파일이다.
- `~/.ros/rtabmap/mari_multisession_merged_merge_report/*`: 실행 환경별로 달라지는 로컬 검증 리포트이다.
