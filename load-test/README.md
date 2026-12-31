# 부하 테스트

내 PC의 k6가 배포 서버에 입찰을 보냅니다. 측정하는 동안에는 백엔드가 실제 DB 대신 측정용 DB(`ddangddang_load`)를 봅니다.

| 파일 | 하는 일 | 실행하는 곳 |
|---|---|---|
| `server.sh` | 측정용 DB로 바꾸기, 정합성 검사, 되돌리기 | 서버 |
| `docker-compose.load.yml` | 백엔드가 측정용 DB를 보게 하는 설정 | `server.sh`가 사용 |
| `seed.sql` / `verify.sql` | 더미 데이터 / 정합성 검사 | `server.sh`가 사용 |
| `run.mjs` | 경매 생성, 실시간 화면 연결, k6 실행, 결과 저장 | 내 PC |
| `bid.js` | 가상 유저 한 명이 하는 일 | `run.mjs`가 사용 |
| `results/results.csv` | 측정할 때마다 한 줄씩 쌓이는 결과 | - |

## 실행

```bash
# 1. 서버: 측정 모드로 (실제 서비스는 잠시 볼 수 없다)
git pull && bash load-test/server.sh on

# 2. 내 PC: 저장소 루트에서
node load-test/run.mjs hold          # 유지하기: 50 → 100 → 200 → 400 → 800명
node load-test/run.mjs burst 1000    # 한 번에 쏘기: 1,000명

# 3. 서버: 정합성 검사 후 되돌리기
bash load-test/server.sh verify
bash load-test/server.sh off
```

- 측정하는 동안 **push하지 않습니다.** 자동 배포가 실제 DB로 되돌립니다.
- 같은 측정을 3번 하고 가운데 값을 씁니다.

## 조건

| 항목 | 값 |
|---|---|
| 더미 데이터 | 회원 600명, 경매 1만 건, 입찰 10만 건 |
| 유지하기 | 준비 운동 1분 → 단계마다 60초 측정. 응답을 받으면 바로 다시 입찰 |
| 입찰 금액 | 유지하기는 절반이 최고가를 노리고 절반은 거절될 금액. 한 번에 쏘기는 무작위 |
| 실시간 화면(SSE) | 100개 |
| 합격 기준 | 시스템 오류 0건, 성공 응답 수 = 저장된 입찰 수. 유지하기는 p95 500ms, p99 1초 이하도 만족 |

## 결과

아직 측정하지 않았습니다.
