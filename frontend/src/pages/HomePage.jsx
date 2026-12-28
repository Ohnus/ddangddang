import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { getAuctions } from "../api/auctions";
import AuctionImage from "../components/AuctionImage";
import StatusBadge from "../components/StatusBadge";
import { useAuth } from "../hooks/useAuth";
import { useNow } from "../hooks/useNow";
import {
  formatDateTime,
  formatPrice,
  formatRoughTime,
  toTimestamp,
} from "../utils/auction";

const FILTERS = [
  { value: "ONGOING", label: "진행 중", empty: "지금 진행 중인 경매가 없습니다." },
  { value: "SCHEDULED", label: "시작 전", empty: "시작을 기다리는 경매가 없습니다." },
  { value: "ENDED", label: "종료", empty: "종료된 경매가 없습니다." },
];

function HomePage() {
  const { member } = useAuth();
  const [params] = useSearchParams();

  const filter =
    FILTERS.find(({ value }) => value === params.get("filter")) ?? FILTERS[0];
  const page = Math.max(0, Number.parseInt(params.get("page"), 10) || 0);

  return (
    <>
      <div className="row">
        <h1>경매</h1>
        {member?.role === "SELLER" && (
          <Link className="button button-primary" to="/auctions/new">
            경매 등록
          </Link>
        )}
      </div>
      <nav className="tabs" aria-label="경매 상태">
        {FILTERS.map(({ value, label }) => (
          <Link
            key={value}
            to={`/?filter=${value}`}
            aria-current={value === filter.value ? "page" : undefined}
          >
            {label}
          </Link>
        ))}
      </nav>
      {/* 조건이 바뀌면 이전 목록과 오류가 남지 않도록 새로 만든다. */}
      <AuctionList
        key={`${filter.value}-${page}`}
        filter={filter.value}
        page={page}
        emptyMessage={filter.empty}
      />
    </>
  );
}

function AuctionList({ filter, page, emptyMessage }) {
  const now = useNow(30000);
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let ignore = false;
    getAuctions({ filter, page })
      .then((data) => !ignore && setResult(data))
      .catch((err) => !ignore && setError(err.message));
    return () => {
      ignore = true;
    };
  }, [filter, page]);

  if (error) {
    return (
      <p className="error" role="alert">
        {error}
      </p>
    );
  }
  if (!result) return <p className="empty">불러오는 중...</p>;
  if (result.auctions.length === 0) return <p className="empty">{emptyMessage}</p>;

  return (
    <>
      <ul className="auction-list">
        {result.auctions.map((auction) => (
          <li key={auction.id}>
            <Link className="card" to={`/auctions/${auction.id}`}>
              <AuctionImage imageUrl={auction.imageUrl} title={auction.title} />
              <div className="card-body">
                <div className="row">
                  <StatusBadge status={auction.status} />
                  <small className="muted">입찰 {auction.bidCount}회</small>
                </div>
                <h2>{auction.title}</h2>
                <CardPrice auction={auction} />
                <small className="muted">{describeTime(auction, now)}</small>
              </div>
            </Link>
          </li>
        ))}
      </ul>
      <nav className="pager" aria-label="페이지">
        {page > 0 && (
          <Link className="button" to={`/?filter=${filter}&page=${page - 1}`}>
            이전
          </Link>
        )}
        {result.hasNext && (
          <Link className="button" to={`/?filter=${filter}&page=${page + 1}`}>
            다음
          </Link>
        )}
      </nav>
    </>
  );
}

function CardPrice({ auction }) {
  const label =
    auction.currentPrice === null
      ? "시작가"
      : auction.status === "SOLD"
        ? "낙찰가"
        : "현재가";

  return (
    <p className="card-price">
      <small className="muted">{label}</small>
      <strong>{formatPrice(auction.currentPrice ?? auction.startPrice)}</strong>
    </p>
  );
}

function describeTime(auction, now) {
  if (auction.status === "SCHEDULED") {
    return `${formatRoughTime(toTimestamp(auction.startAt) - now)} 시작`;
  }
  if (auction.status === "ONGOING") {
    return `${formatRoughTime(toTimestamp(auction.endAt) - now)} 마감`;
  }
  return `${formatDateTime(auction.endAt)} 마감`;
}

export default HomePage;
