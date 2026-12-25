const API_BASE_URL = import.meta.env.VITE_API_BASE_URL;

// 백엔드 에러 응답: { status, message, errors: [{ field, rejectedValue, reason }] }
export class ApiError extends Error {
  constructor(status, message, errors = []) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.errors = errors;
  }
}

// 성공하면 응답의 data만 돌려주고, 실패하면 ApiError를 던진다.
export async function request(
  path,
  { method = "GET", body, accessToken } = {}
) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;

  let res;
  try {
    res = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      credentials: "include", // Refresh Token 쿠키
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, "서버에 연결할 수 없습니다.");
  }

  const result = await res.json().catch(() => null);

  if (!res.ok) {
    throw new ApiError(
      res.status,
      result?.message ?? "요청을 처리하지 못했습니다.",
      result?.errors
    );
  }

  return result?.data;
}
