import { request } from "./client";

const AUCTIONS_PATH = "/api/v1/auctions";

export const getAuctions = ({ filter, page }) =>
  request(`${AUCTIONS_PATH}?${new URLSearchParams({ filter, page })}`);

export const getAuction = (id) =>
  request(`${AUCTIONS_PATH}/${encodeURIComponent(id)}`);

// 로그인이 필요하므로 useAuth()의 authFetch를 받아서 쓴다.
// 비워 둔 값은 보내지 않는다(시작 시각이 없으면 바로 시작, 사진은 선택).
export function createAuction(authFetch, form, image) {
  const body = new FormData();
  Object.entries(form).forEach(([name, value]) => {
    if (value !== "") body.append(name, value);
  });
  if (image) body.append("image", image);

  return authFetch(AUCTIONS_PATH, { method: "POST", body });
}
