const API_BASE_URL = import.meta.env.VITE_API_BASE_URL;
const GET_TIMEOUT_MS = 5000;

// 백엔드 에러 응답: { status, code, message, errors: [{ field, rejectedValue, reason }], detail }
// code는 사유를 구분하는 이름(예: BID_PRICE_TOO_LOW), detail은 사유에 따라 추가로 오는 값이다.
export class ApiError extends Error {
  constructor(status, message, { code, errors = [], detail } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.errors = errors;
    this.detail = detail;
  }
}

// 사진("/images/...")이나 SSE처럼 브라우저가 직접 여는 주소를 만든다.
export const toApiUrl = (path) => `${API_BASE_URL}${path}`;

// 성공하면 응답의 data만 돌려주고, 실패하면 ApiError를 던진다.
export async function request(
  path,
  { method = "GET", body, accessToken } = {}
) {
  // FormData는 브라우저가 구분자(boundary)까지 넣어 Content-Type을 정하므로 직접 지정하지 않는다.
  const isJson = body !== undefined && !(body instanceof FormData);
  const headers = {};
  if (isJson) headers["Content-Type"] = "application/json";
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;

  // 조회만 시간을 제한한다. 입찰 같은 요청은 중간에 끊어도 서버에서는 처리됐을 수 있다.
  const signal =
    method === "GET" ? AbortSignal.timeout(GET_TIMEOUT_MS) : undefined;

  let res;
  let result;
  try {
    res = await fetch(toApiUrl(path), {
      method,
      headers,
      credentials: "include", // Refresh Token 쿠키
      body: isJson ? JSON.stringify(body) : body,
      signal,
    });
    result = await res.json().catch((error) => {
      if (signal?.aborted) throw error;
      return null; // 본문이 없는 응답
    });
  } catch {
    throw new ApiError(0, "서버에 연결할 수 없습니다.");
  }

  if (!res.ok) {
    throw new ApiError(
      res.status,
      result?.message ?? "요청을 처리하지 못했습니다.",
      result ?? undefined
    );
  }

  return result?.data;
}
