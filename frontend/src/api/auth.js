import { request } from "./client";

export const login = (email, password) =>
  request("/api/v1/auth/login", {
    method: "POST",
    body: { email, password },
  });

export const logout = () =>
  request("/api/v1/auth/logout", { method: "POST" });

// 재발급하면 이전 Refresh Token은 바로 무효가 된다.
// 여러 요청이 동시에 401을 받아도 재발급은 한 번만 하고 결과를 함께 쓴다.
let reissuing = null;

export function reissue() {
  reissuing ??= request("/api/v1/auth/reissue", {
    method: "POST",
  }).finally(() => {
    reissuing = null;
  });
  return reissuing;
}
