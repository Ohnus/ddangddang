import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { getAuction } from "../api/auctions";
import AuctionImage from "../components/AuctionImage";
import BidPanel from "../components/BidPanel";
import StatusBadge from "../components/StatusBadge";
import { useAuctionStream } from "../hooks/useAuctionStream";
import { useAuth } from "../hooks/useAuth";
import { useNow } from "../hooks/useNow";
import {
  formatCountdown,
  formatDateTime,
  formatPrice,
  isFinished,
  STATUS_LABEL,
  toTimestamp,
} from "../utils/auction";

const URGENT_MS = 60 * 1000;

function AuctionDetailPage() {
  const { id } = useParams();
  // 다른 경매로 이동하면 이전 경매가 잠깐 보이지 않도록 새로 만든다.
  return <AuctionLoader key={id} id={id} />;
}

function AuctionLoader({ id }) {
  const [auction, setAuction] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let ignore = false;
    getAuction(id)
      .then((data) => !ignore && setAuction(data))
      .catch((err) => !ignore && setError(err.message));
    return () => {
      ignore = true;
    };
  }, [id]);

  if (error) {
    return (
      <p className="error" role="alert">
        {error}
      </p>
    );
  }
  if (!auction) return <p className="empty">불러오는 중...</p>;

  return <AuctionDetail auction={auction} />;
}

function AuctionDetail({ auction }) {
  const { live, connected, clockOffset, applyUpdate } =
    useAuctionStream(auction);
  const finished = isFinished(live.status);

  return (
    <article className="auction-detail">
      <div className="auction-photo">
        <AuctionImage imageUrl={auction.imageUrl} title={auction.title} />
        {finished && (
          <span className={`stamp stamp-${live.status.toLowerCase()}`}>
            {STATUS_LABEL[live.status]}
          </span>
        )}
      </div>

      <section className="bid-panel">
        <div className="row">
          <StatusBadge status={live.status} />
          {!finished && (
            <span className={connected ? "live live-on" : "live"} role="status">
              {connected ? "실시간" : "재연결 중"}
            </span>
          )}
        </div>
        <h1>{auction.title}</h1>
        <p className="muted">판매자 {auction.sellerNickname}</p>

        <PriceBoard
          live={live}
          startPrice={auction.startPrice}
          initialBidSeq={auction.bidCount}
        />
        {finished ? (
          <Result live={live} />
        ) : (
          <>
            <Countdown
              key={live.status}
              auction={auction}
              status={live.status}
              clockOffset={clockOffset}
            />
            <BidPanel
              auction={auction}
              live={live}
              onBidAccepted={applyUpdate}
            />
          </>
        )}
      </section>

      <section className="auction-info">
        <h2>물건 설명</h2>
        <p className="description">{auction.description}</p>
        <dl>
          <dt>시작가</dt>
          <dd>{formatPrice(auction.startPrice)}</dd>
          <dt>최소 입찰 단위</dt>
          <dd>{formatPrice(auction.minBidUnit)}</dd>
          <dt>시작</dt>
          <dd>{formatDateTime(auction.startAt)}</dd>
          <dt>마감</dt>
          <dd>{formatDateTime(auction.endAt)}</dd>
        </dl>
      </section>
    </article>
  );
}

function PriceBoard({ live, startPrice, initialBidSeq }) {
  const hasBid = live.currentPrice !== null;
  const label = !hasBid
    ? "시작가"
    : live.status === "SOLD"
      ? "낙찰가"
      : "현재가";

  return (
    <div className="price-board" aria-live="polite">
      <span className="muted">{label}</span>
      {/* 새 입찰이 오면 key가 바뀌어 강조 효과가 다시 시작된다. */}
      <strong
        key={live.bidSeq}
        className={live.bidSeq > initialBidSeq ? "price price-changed" : "price"}
      >
        {formatPrice(hasBid ? live.currentPrice : startPrice)}
      </strong>
      <span className="muted">
        {hasBid
          ? `입찰 ${live.bidSeq}회 · ${live.status === "SOLD" ? "낙찰자" : "최고 입찰자"} ${live.highestBidderNickname}`
          : "아직 입찰이 없습니다"}
      </span>
    </div>
  );
}

// 표시용이다. 0이 돼도 결과는 서버의 마감 이벤트를 받은 뒤에 보여준다.
function Countdown({ auction, status, clockOffset }) {
  const now = useNow(250) + clockOffset;
  const isScheduled = status === "SCHEDULED";
  const remaining =
    toTimestamp(isScheduled ? auction.startAt : auction.endAt) - now;

  if (remaining <= 0) {
    return (
      <p className="countdown">
        {isScheduled ? "곧 시작합니다" : "결과를 확인하고 있습니다"}
      </p>
    );
  }
  return (
    <p
      className={
        !isScheduled && remaining <= URGENT_MS
          ? "countdown countdown-urgent"
          : "countdown"
      }
    >
      <span>{isScheduled ? "시작까지" : "마감까지"}</span>
      <time>{formatCountdown(remaining)}</time>
    </p>
  );
}

function Result({ live }) {
  const { member } = useAuth();

  if (live.status === "SOLD") {
    return live.highestBidderNickname === member?.nickname ? (
      <p className="notice notice-good" role="status">
        축하합니다. 이 물건을 낙찰받았습니다.
      </p>
    ) : (
      <p className="notice" role="status">
        {live.highestBidderNickname} 님이 낙찰받았습니다.
      </p>
    );
  }
  return (
    <p className="notice" role="status">
      {live.status === "UNSOLD"
        ? "입찰이 없어 유찰됐습니다."
        : "관리자가 중단한 경매입니다."}
    </p>
  );
}

export default AuctionDetailPage;
