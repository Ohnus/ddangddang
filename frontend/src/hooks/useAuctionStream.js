import { useCallback, useEffect, useState } from "react";
import { openAuctionStream } from "../api/auctions";
import { isFinished, toTimestamp } from "../utils/auction";

const RETRY_MS = 3000;

const statusOrder = (status) =>
  status === "SCHEDULED" ? 0 : isFinished(status) ? 2 : 1;

// 늦게 도착한 옛날 값이 화면을 되돌리지 않게, 더 최신일 때만 바꾼다.
// 상태는 앞으로만 진행하고, 상태가 같으면 입찰 순번이 큰 쪽이 최신이다.
function pickNewer(prev, next) {
  const progress = statusOrder(next.status) - statusOrder(prev.status);
  if (progress !== 0) return progress > 0 ? next : prev;
  return next.bidSeq > prev.bidSeq ? next : prev;
}

// 상세 조회 결과에서 시작해 실시간으로 바뀌는 값을 이어받는다.
// live: { status, currentPrice, minBidPrice, bidSeq, highestBidderNickname }
export function useAuctionStream(auction) {
  const { id } = auction;
  const [live, setLive] = useState(() => ({
    status: auction.status,
    currentPrice: auction.currentPrice,
    minBidPrice: auction.minBidPrice,
    bidSeq: auction.bidCount,
    highestBidderNickname: auction.highestBidderNickname,
  }));
  const [connected, setConnected] = useState(false);
  // 서버 시각 - 내 PC 시각. PC 시계가 틀려도 남은 시간이 맞게 나온다.
  const [clockOffset, setClockOffset] = useState(0);

  const applyUpdate = useCallback(
    (next) => setLive((prev) => pickNewer(prev, next)),
    []
  );

  const finished = isFinished(live.status);

  useEffect(() => {
    if (finished) return;

    let source;
    let retryTimer;

    const connect = () => {
      source = openAuctionStream(id);
      source.onopen = () => setConnected(true);
      source.addEventListener("auction", (event) => {
        const { serverTime, ...next } = JSON.parse(event.data);
        setClockOffset(toTimestamp(serverTime) - Date.now());
        applyUpdate(next);
      });
      source.onerror = () => {
        setConnected(false);
        // 보통은 브라우저가 알아서 다시 연결한다. 서버가 오류로 응답하면 포기하므로 그때만 직접 다시 연결한다.
        if (source.readyState === EventSource.CLOSED) {
          retryTimer = setTimeout(connect, RETRY_MS);
        }
      };
    };
    connect();

    return () => {
      clearTimeout(retryTimer);
      source.close();
    };
  }, [id, finished, applyUpdate]);

  return { live, connected, clockOffset, applyUpdate };
}
