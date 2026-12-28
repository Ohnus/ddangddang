import { request, toApiUrl } from "./client";

const AUCTIONS_PATH = "/api/v1/auctions";
const auctionPath = (id) => `${AUCTIONS_PATH}/${encodeURIComponent(id)}`;

export const getAuctions = ({ filter, page }) =>
  request(`${AUCTIONS_PATH}?${new URLSearchParams({ filter, page })}`);

export const getAuction = (id) => request(auctionPath(id));

// 현재가와 상태를 실시간으로 받는 연결. 공개 정보라 인증이 필요 없다.
export const openAuctionStream = (id) =>
  new EventSource(toApiUrl(`${auctionPath(id)}/stream`));

// 아래는 로그인이 필요하므로 useAuth()의 authFetch를 받아서 쓴다.

// 비워 둔 값은 보내지 않는다(시작 시각이 없으면 바로 시작, 사진은 선택).
export function createAuction(authFetch, form, image) {
  const body = new FormData();
  Object.entries(form).forEach(([name, value]) => {
    if (value !== "") body.append(name, value);
  });
  if (image) body.append("image", image);

  return authFetch(AUCTIONS_PATH, { method: "POST", body });
}

export const placeBid = (authFetch, id, price) =>
  authFetch(`${auctionPath(id)}/bids`, { method: "POST", body: { price } });
