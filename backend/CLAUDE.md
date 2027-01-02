# backend/CLAUDE.md

백엔드 전용 규칙입니다. 경매 규칙, 비교 조건, 정합성 검증 항목은 루트 `CLAUDE.md`를 따릅니다.

**현재 상태**: 공통 구조(`global/`), 회원·인증, 경매 등록·목록·상세, 입찰(비관적 락), 시작·마감·강제 중단, 실시간 전달(SSE)이 구현돼 있습니다. 나머지 입찰 방식 3종(5장)은 아직 설계만 있습니다. 구현하면서 달라진 내용은 이 파일도 같이 고치세요.

---

## 1. 커맨드

Windows cmd에서는 `gradlew.bat`, PowerShell에서는 `.\gradlew.bat`, Git Bash에서는 `./gradlew`를 씁니다.

```bash
./gradlew bootRun                          # 로컬 실행 (포트 8099, MySQL·Redis가 떠 있어야 함)
./gradlew test                             # 전체 테스트 (Docker 필요 — Testcontainers)
./gradlew test --tests "*MemberAuthIntegrationTest"
./gradlew build
```

`.env`는 저장소 루트의 것을 `spring.config.import`로 읽습니다. 별도 라이브러리는 쓰지 않습니다. 같은 이름의 환경변수가 있으면 환경변수가 우선합니다. 테스트는 `.env` 없이 돌아야 하므로, 필수 값을 추가하면 `application-test.yaml`에도 넣습니다.

---

## 2. 패키지와 공통 규칙

```
com.ddangddang
├─ domain/<feature>/{controller,dto/{request,response},entity,repository,service}
│    member / auction / bid
└─ global/{auth,config,exception,image,response}
```

- **응답**: `ResultResponse<T>` + `ResultCode` enum. 임시 응답 바디를 만들지 말고 `ResultCode`에 추가합니다.
- **예외**: 비즈니스 규칙 위반은 `BusinessException(ErrorCode.X)`. 변환은 `GlobalExceptionHandler` 한 곳에서만 하고 컨트롤러별 try/catch는 금지합니다. 클라이언트 잘못은 4xx로 나가야 합니다. 5xx는 부하 테스트에서 시스템 오류로 집계됩니다.
- 에러 응답의 `code`는 `ErrorCode` 이름입니다. 화면과 부하 테스트는 메시지가 아니라 이 값으로 사유를 구분하므로 이름을 함부로 바꾸지 않습니다.
- 메시지 말고 더 알려줄 값이 있으면 `BusinessException.getDetail()`을 재정의합니다. 응답의 `detail`에 담깁니다. 입찰 거절은 `BidRejectedException`이 현재가와 최소 입찰 금액을 담습니다.
- **API 경로**: `/api/v1/...`
- **입찰 거절도 `ErrorCode`로 구분**합니다: 가격 미달 / 마감됨 / 진행 중 아님 / 재시도 소진. 부하 테스트에서 나눠 집계해야 하므로 하나로 합치지 마세요. `BidService`가 결과별로 `bid_requests_total{result=...}`에 셉니다.
- **금액은 `long` / `BIGINT`** (원 단위). `double`, `float` 금지.
- **시간대는 JVM, MySQL, 커넥션 모두 `Asia/Seoul`로 통일**합니다. JVM은 `build.gradle`에서 고정했고, 배포할 때는 `-Duser.timezone=Asia/Seoul`을 따로 지정해야 합니다. 앱 시각은 `Clock` 빈으로 주입받아 테스트에서 고정할 수 있게 합니다.

---

## 3. 회원·인증

이전 프로젝트(`tickle-settlement`)에서 가져와 고친 코드입니다. **원본 프로젝트는 읽기만 하고 수정하지 마세요.**

구조 (STATELESS):
- 로그인(`LoginFilter`)과 로그아웃(`LogoutFilter`)은 컨트롤러가 아니라 **필터가 처리**합니다. `AuthDummyController`는 Swagger 문서용이며 실제로 호출되지 않습니다.
- Access는 응답 바디로 주고 `Authorization: Bearer`로 받습니다. Refresh는 HttpOnly 쿠키 + Redis 화이트리스트(`refresh:user:{id}`)입니다. 회원당 하나라서 다른 기기에서 로그인하면 이전 기기는 재발급이 안 됩니다.
- 재발급하면 Refresh Token도 바뀌고 이전 것은 바로 무효가 됩니다.
- `JwtFilter`는 **`LogoutFilter` 앞**에 등록합니다. 뒤에 두면 로그아웃 시점에 인증 정보가 비어 있습니다.
- 쿠키의 `Secure`는 `COOKIE_SECURE`로 정합니다. 기본값은 `false`(로컬)이고, HTTPS로 배포하는 `infra/docker-compose.prod.yml`에서만 `true`입니다.

인가 (`SecurityConfig`, 경매 규칙도 미리 등록돼 있음):

| 요청 | 허용 |
|---|---|
| `GET /api/v1/auctions/**` (목록·상세·SSE), `GET /images/**` | 모두 |
| `POST /api/v1/auctions` | `SELLER` |
| `POST /api/v1/auctions/{id}/bids` | `BUYER` |
| `POST /api/v1/auctions/{id}/cancel` | `ADMIN` |
| 가입, 로그인, 로그아웃, 재발급, 중복 확인, Swagger, `/actuator/health`, `/actuator/prometheus` | 모두 |
| 그 외 | 로그인한 회원 |

- 배포 서버에서는 `/actuator/**`를 외부에 열지 않습니다. Prometheus만 내부 네트워크로 접근합니다.
- 관리자 계정은 가입 API로 만들 수 없습니다. DB에 직접 넣습니다.

---

## 4. 영속성 (MySQL 8.4)

- DDL은 `resources/schema/ddangddang-schema.sql`이 전담하고 `ddl-auto: validate`를 씁니다. 테이블 변경은 반드시 스크립트를 고칩니다.
- MySQL은 `CREATE INDEX IF NOT EXISTS`를 지원하지 않습니다. 인덱스는 `CREATE TABLE IF NOT EXISTS` 안에 함께 선언합니다.
- **`spring.jpa.open-in-view: false` 필수.** 켜 두면 SSE 연결이 유지되는 동안 DB 커넥션까지 붙잡을 수 있습니다.
- `bid`에는 `UNIQUE (auction_id, bid_seq)`를 둡니다. 정합성 규칙은 CHECK 제약으로도 막습니다. 제약 위반은 정상 거절이 아니라 **버그 신호**이므로 잡아서 숨기지 마세요.
- `auction.image_path`에는 저장 위치만 넣고 전체 URL은 넣지 않습니다. 저장소가 바뀌어도 데이터를 고치지 않기 위해서입니다.
- **사진**은 `ImageStorage`가 서버 디스크(`IMAGE_DIR`, 기본 `backend/uploads`)에 저장하고 `/images/**`로 공개합니다. 형식은 확장자가 아니라 파일 앞부분의 바이트로 판단합니다(JPG·PNG·WebP, 5MB 이하). 배포할 때는 `IMAGE_DIR`을 컨테이너 밖 볼륨으로 지정해야 재배포해도 사진이 남습니다.
- 파일 저장처럼 오래 걸리는 일은 트랜잭션 밖에서 합니다. DB 저장이 실패하면 저장한 파일을 지웁니다.
- JPQL·네이티브 UPDATE에는 JPA Auditing이 적용되지 않습니다. `updated_at`을 직접 갱신합니다.

### MySQL 동시성 함정

1. **기본 격리 수준이 `REPEATABLE READ`입니다.** 트랜잭션에서 일반 `SELECT`를 먼저 하면 이후 일반 조회는 그 시점의 옛날 값을 봅니다. 입찰 트랜잭션에서는 **락 조회나 UPDATE를 첫 번째 DB 작업으로** 둡니다.
2. **이미 읽은 엔티티는 락 조회를 해도 옛날 값일 수 있습니다.** JPA 1차 캐시 때문입니다. 락 없이 먼저 조회한 경매를 같은 트랜잭션에서 다시 락으로 조회하지 마세요.
3. **`bid`에 `auction` FK가 있으면 교착이 생길 수 있습니다.** 자식 INSERT가 부모 행에 공유 락을 걸기 때문에, 두 트랜잭션이 INSERT 후 같은 경매를 UPDATE하면 서로를 기다립니다. **경매 UPDATE를 먼저 DB에 보낸 뒤(`flush`) 입찰을 INSERT**합니다.
4. **`NOW()`는 문장 시작 시각입니다.** 락 대기 중 마감이 지나도 통과합니다. SQL에서 마감을 비교할 때는 실제 실행 시각인 **`SYSDATE(6)`** 를 씁니다.

---

## 5. 입찰 처리

`BidProcessor` 인터페이스와 구현체 4종을 두고 `bid.strategy` 설정값(`pessimistic | optimistic | conditional | redis`)으로 선택합니다. 지금은 `pessimistic`만 있습니다. 입찰(`place`)뿐 아니라 **시작(`open`), 마감(`close`), 강제 중단(`cancel`)도 이 인터페이스를 거칩니다**.

**입찰은 DB 커넥션을 받기 전에 `BidQueue`에서 온 순서대로 줄을 섭니다.** HikariCP는 기다린 순서를 지키지 않아, 먼저 온 입찰이 밀리는 사이 가격이 올라 거절될 수 있습니다.

- 한 번에 들어가는 입찰은 `DB_POOL_SIZE - 2`건입니다. 2개는 마감 처리, 조회, SSE가 씁니다. 입찰이 전부 가져가면 커넥션 풀에서 다시 줄이 생깁니다.
- 줄은 **트랜잭션 바깥**에서 섭니다. 트랜잭션이 먼저 시작되면 커넥션을 받은 뒤에 줄을 서게 됩니다.
- 3초(커넥션 대기 제한과 같은 값) 안에 차례가 오지 않으면 `SERVER_BUSY`(503)입니다. 정상 거절이 아니라 시스템 오류입니다.
- 줄의 길이는 `bid_queue_waiting` 메트릭으로 봅니다. 커넥션 풀의 대기 수에는 나타나지 않습니다.
- Redis 방식은 거절할 입찰까지 이 줄에 세우면 효과가 없어집니다. 구현할 때 **DB에 저장하는 부분만** 줄을 서게 옮깁니다.

입찰 성공 조건은 `Auction.validateBid()` 한 곳에 모읍니다. 조건부 UPDATE와 Lua는 같은 규칙을 SQL·스크립트로 다시 쓸 수밖에 없으므로, **규칙을 바꾸면 세 곳을 함께 고치고** 4종에 같은 경계값 테스트를 돌립니다.

| 방식 | 지킬 것 |
|---|---|
| 비관적 락 | 마감 시각은 **락을 얻은 뒤의 시각**으로 판단 |
| 낙관적 락 | 재시도는 **트랜잭션 바깥**에서, 시도마다 새 트랜잭션으로. 최대 3회. 재시도할 때마다 최신 값으로 다시 검증 |
| 조건부 UPDATE | 아래 SQL. 영향 행이 0이면 경매를 다시 조회해 거절 사유를 구분 |
| Redis Lua | 아래 참고 |

```sql
UPDATE auction
SET current_price = :price,
    highest_bidder_id = :bidderId,
    bid_count = bid_count + 1,
    updated_at = SYSDATE(6)
WHERE auction_id = :auctionId
  AND status = 'ONGOING'
  AND end_at > SYSDATE(6)
  AND ( (bid_count = 0 AND :price >= start_price)
     OR (bid_count > 0 AND :price >= current_price + min_bid_unit) )
```

`bid_seq`는 갱신된 `bid_count` 값입니다. UPDATE한 행은 커밋 전까지 잠겨 있으므로 같은 트랜잭션에서 다시 읽으면 자기 순번입니다.

### Redis Lua

- 상태, 마감 시각, 가격 검증과 순번 발급을 스크립트 하나에서 처리합니다. 시각은 Redis `TIME`을 씁니다.
- **승인 순서와 DB 저장 순서가 다를 수 있습니다.** DB의 현재가는 자기 순번이 더 클 때만 갱신합니다(`bid_count < :seq`).
- 마감은 Redis에서 먼저 닫아 새 승인을 막고, **승인된 마지막 순번까지 DB에 저장된 것을 확인한 뒤** 낙찰을 확정합니다.
- **미결정**: Redis 승인 후 DB 저장이 실패했을 때의 처리, Redis 재시작 시 복구. 구현 전에 정하고 여기에 기록합니다. 임의로 정하지 말고 먼저 물어보세요.

### 시작·마감 스케줄러

- `AuctionScheduler`가 1초 간격으로 대상을 찾고, 상태를 바꿀지는 `BidProcessor`가 락을 얻은 뒤 다시 판단합니다.
- 디버깅할 때 멈추는 것이 불편하면 `.env`에 `AUCTION_SCHEDULER_ENABLED=false`를 넣습니다. 코드를 주석 처리하지 마세요. 커밋되면 경매가 자동으로 끝나지 않습니다.
- 테스트에서는 꺼 두었습니다(`auction.scheduler.enabled: false`). 필요하면 `auctionScheduler.run()`을 직접 호출합니다.
- 시작 시각을 비우고 등록한 경매는 처음부터 `ONGOING`입니다. 스케줄러는 시작 시각이 미래인 경매만 엽니다.
- 시작 시각이 된 경매는 `ONGOING`으로, 마감 시각이 지난 경매는 `SOLD`/`UNSOLD`로 바꿉니다.
- 경매마다 별도 트랜잭션으로 처리해 하나가 실패해도 나머지는 진행합니다.
- 두 번 실행돼도 결과가 같아야 합니다. 이미 끝난 경매는 건너뜁니다.
- 스케줄러가 늦게 돌아도 입찰은 마감 시각 비교에서 거절됩니다. 강제 중단도 마감 시각이 지났으면 거절합니다.

---

## 6. SSE

- `GET /api/v1/auctions/{id}/stream`, 인증 없음. 브라우저 `EventSource`는 `Authorization` 헤더를 보낼 수 없고, 현재가는 공개 정보입니다.
- 연결 직후 현재 상태를 한 번 보내고, 이후 입찰 성공·시작·마감·중단 때 보냅니다. 경매가 끝나면 서버가 연결을 닫습니다. 재연결한 화면도 이것으로 최신 값을 맞춥니다.
- 이벤트에 `bidSeq`를 넣습니다. 전송 순서가 뒤바뀌어도 화면이 옛날 가격으로 돌아가지 않게 하기 위해서입니다.
- `BidProcessor` 구현체는 상태나 현재가를 바꾸면 트랜잭션 안에서 `AuctionChangedEvent`를 발행합니다. **새 방식을 추가할 때 빠뜨리면 화면이 갱신되지 않습니다.**
- `AuctionStreamService`가 `@TransactionalEventListener`(커밋 후)로 받아 **전용 스레드 하나로** 보냅니다. 구독자가 많거나 느려도 입찰 응답이 늦어지면 안 됩니다.
- 이벤트에는 값을 담지 않습니다. 보낼 때 DB에서 최신 값을 읽고, 기다리는 동안 생긴 변경은 한 번으로 합칩니다. 모든 입찰을 하나씩 보내지 않으므로 화면은 중간 가격을 건너뛸 수 있습니다.
- 15초마다 빈 신호를 보내 끊긴 연결을 정리합니다. 연결 수는 `sse_subscribers` 메트릭으로 봅니다.
- **한계**: 전송 스레드가 하나라서 응답 없는 구독자 하나가 다른 화면의 갱신을 늦출 수 있습니다. 부하 테스트에서 확인합니다.
- 전송 실패는 로그만 남기고 그 연결을 정리합니다. 완료·타임아웃·에러 때 반드시 구독 목록에서 제거합니다.
- 종료할 때는 `ContextClosedEvent`에서 연결을 먼저 닫습니다. `@PreDestroy`에서 닫으면 스프링이 끝나지 않는 연결을 먼저 기다리느라 재배포가 10초 길어집니다.
- 서버는 한 대를 전제로 합니다. 여러 대로 늘릴 때의 Redis Pub/Sub은 필요해지면 결정합니다.

---

## 7. 테스트

- **단위**: JUnit5 + Mockito. 입찰가 비교, 상태 전이
- **슬라이스**: `@WebMvcTest`
- **통합**: `@IntegrationTest`(`support/`)를 붙이면 전체 컨텍스트 + Testcontainers(`mysql:8.4`, `redis:7.2`)로 돕니다. 이미지 태그와 옵션은 `infra/docker-compose.yml`과 같게 유지합니다. MySQL 데이터 폴더만 메모리(tmpfs)에 두어 빨리 뜨게 했습니다. 자동 롤백이 없으니 유니크한 값은 테스트마다 다르게 씁니다. H2는 락 동작이 달라 쓰지 않습니다.
- **동시성 테스트는 반드시 통합 테스트**로 만들고, 방식 4종에 같은 테스트를 돌립니다.
  - `ExecutorService` + `CountDownLatch`로 동시에 출발시킵니다.
  - 테스트 메서드에 `@Transactional`을 붙이지 않습니다. 다른 스레드에서 준비 데이터가 보이지 않습니다. 데이터는 직접 정리합니다.
  - 루트 `CLAUDE.md` 6장의 검증 항목을 모두 확인합니다.
  - 동시성 처리가 없는 버전은 `src/test`의 `UnsafeBidProcessor`입니다. 문제를 재현할 때만 쓰고 `main`으로 옮기지 않습니다.
  - 서로 다른 금액 / 모두 같은 금액 / 마감과 동시 입찰, 세 가지 상황을 포함합니다.
- `@DisplayName`은 한글 문장으로 쓰고 마침표로 끝냅니다.

---

## 8. 부하 테스트 전 확인

- `SQL_LOG_LEVEL=OFF`로 SQL 로그를 끕니다.
- 커넥션 풀(`DB_POOL_SIZE`), 톰캣 스레드 수는 4종 모두 같은 값으로 고정하고 기록합니다.
- 로그인(BCrypt)이 측정에 섞이지 않도록 토큰은 미리 발급합니다.
