# frontend/CLAUDE.md

프론트엔드 전용 규칙입니다. 경매 규칙과 범위는 루트 `CLAUDE.md`를 따릅니다.

**현재 상태**: 로그인·가입, 경매 목록·상세·등록 화면이 있습니다. 입찰과 SSE(5, 6장)는 아직 없고 설계만 있습니다. 구현하면서 달라진 내용은 이 파일도 같이 고치세요.

**이 프로젝트의 중심은 백엔드입니다.** 프론트는 입찰 경쟁과 실시간 반영을 눈으로 보여줄 최소 화면만 만듭니다. 디자인 시스템, 애니메이션, 다국어, 추가 화면은 요청 없이 만들지 마세요.

---

## 1. 스택과 커맨드

React 19, **JavaScript**, Vite, React Router. TypeScript는 쓰지 않습니다. HTTP는 기본 `fetch`, 로그인 상태는 Context, 스타일은 `index.css` 하나로 처리합니다. 라이브러리는 먼저 물어보고 추가합니다.

```bash
npm install
npm run dev       # 포트 5173 고정 (백엔드 CORS 허용 주소와 같아야 함)
npm run lint      # 작업을 마치기 전에 lint와 build 통과 확인
npm run build
```

- API 주소는 `VITE_API_BASE_URL`로 받습니다(로컬 `http://localhost:8099`). 값은 `frontend/`가 아니라 **저장소 루트의 `.env`** 에 있습니다. 코드에 직접 쓰지 마세요.
- `VITE_`로 시작하는 값은 브라우저에 그대로 공개됩니다. 비밀 값을 넣지 않습니다.

---

## 2. 화면

| 경로 | 화면 | 내용 |
|---|---|---|
| `/login`, `/signup` | 로그인·가입 | 가입 시 구매자/판매자 선택 |
| `/` | 경매 목록 | 진행 중·시작 전·종료 구분, 사진, 현재가, 마감 시각 |
| `/auctions/:id` | 경매 상세 | 사진, 가격, 기간. (예정) 현재가 실시간 반영, 남은 시간, 입찰, 결과 |
| `/auctions/new` | 경매 등록 | 판매자만 |

---

## 3. 구조

```
src/
├─ api/          client.js(공통 요청, ApiError), 도메인별 호출 함수
├─ auth/         AuthContext, AuthProvider (토큰, 로그인 회원)
├─ hooks/        useAuth / useAuctionStream (예정)
├─ components/   여러 화면에서 쓰는 것만
├─ pages/        화면
├─ utils/        금액·시각 표시, 상태 이름
└─ App.jsx       라우팅
```

- 컴포넌트에서 `fetch`를 직접 부르지 않습니다. 공개 API는 `api/`의 함수, 로그인이 필요한 API는 `useAuth()`의 `authFetch(path, options)`를 씁니다.
- 둘 다 성공하면 응답의 `data`만 돌려주고, 실패하면 `ApiError`(`status`, `message`, `errors`)를 던집니다.
- 사진 주소(`imageUrl`)는 `/images/...` 형태로 오므로 `toAssetUrl()`을 거쳐 씁니다. 파일을 보낼 때는 `body`에 `FormData`를 넣습니다.
- 타입 검사가 없으므로 백엔드 DTO 필드 이름이 바뀌면 사용하는 곳을 검색해 같은 작업에서 고칩니다.

---

## 4. 인증

- Access Token은 **메모리(`AuthProvider`의 ref)에만** 둡니다. `localStorage`에 저장하거나 콘솔에 출력하지 않습니다.
- Refresh Token은 HttpOnly 쿠키라 JS로 읽을 수 없습니다. 모든 요청에 `credentials: "include"`가 들어갑니다.
- 새로고침하면 `/api/v1/auth/reissue`로 로그인을 복구합니다. 비로그인 상태에서 이 요청이 401인 것은 정상입니다.
- 401을 받으면 재발급 후 원래 요청을 **한 번만** 다시 보냅니다. 재발급하면 이전 Refresh Token이 무효가 되므로, 동시에 여러 요청이 401을 받아도 재발급은 한 번만 호출합니다(`api/auth.js`의 `reissue`).
- 로그인한 회원은 `useAuth().member`(`id`, `email`, `nickname`, `role`)이고, 비로그인이면 `null`입니다.

---

## 5. 실시간 현재가 (SSE)

- 기본 `EventSource`로 `/api/v1/auctions/{id}/stream`을 구독합니다. 인증이 필요 없으므로 polyfill을 쓰지 않습니다.
- `useAuctionStream` 훅 한 곳에서만 연결하고, 화면을 벗어나면 `close()`합니다.
- 이벤트의 `bidSeq`가 지금 값보다 **클 때만** 가격을 반영합니다. 단, 마감·중단 이벤트는 `bidSeq`가 같아도 반영합니다.
- 연결이 끊기면 "재연결 중"을 표시합니다. 끝난 경매는 연결을 닫습니다.

---

## 6. 입찰 화면

- **성공 여부는 서버가 결정합니다.** 서버 응답 전에 현재가를 미리 바꾸지 않습니다.
- 입력값의 최소 금액 안내는 편의 기능일 뿐입니다. 화면의 현재가는 이미 옛날 값일 수 있습니다.
- 요청 중에는 버튼을 막아 중복 입찰을 방지합니다. **입찰 요청은 자동으로 재시도하지 않습니다** (401 재발급 후 1회는 예외).
- 거절 사유를 구분해 보여줍니다: 더 높은 입찰이 있음 / 마감됨 / 진행 중 아님 / 요청이 몰려 실패.
- 남은 시간은 표시용입니다. 사용자 PC 시계가 틀릴 수 있으므로, 0이 돼도 결과는 서버의 마감 이벤트를 받은 뒤 표시합니다.
- 금액은 정수로 다루고 표시할 때만 `toLocaleString('ko-KR')`을 씁니다.
