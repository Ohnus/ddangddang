import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { getAuctions } from "../api/auctions";
import AuctionImage from "../components/AuctionImage";
import { useAuth } from "../hooks/useAuth";
import { formatDateTime, formatPrice, STATUS_LABEL } from "../utils/auction";

const FILTERS = [
  { value: "ONGOING", label: "진행 중" },
  { value: "SCHEDULED", label: "시작 전" },
  { value: "ENDED", label: "종료" },
];

function HomePage() {
  const { member } = useAuth();
  const [params] = useSearchParams();

  const filter =
    FILTERS.find(({ value }) => value === params.get("filter"))?.value ??
    "ONGOING";
  const page = Math.max(0, Number.parseInt(params.get("page"), 10) || 0);

  return (
    <>
      <div className="title-row">
        <h1>경매 목록</h1>
        {member?.role === "SELLER" && <Link to="/auctions/new">경매 등록</Link>}
      </div>
      <nav className="tabs">
        {FILTERS.map(({ value, label }) => (
          <Link
            key={value}
            to={`/?filter=${value}`}
            aria-current={value === filter ? "page" : undefined}
          >
            {label}
          </Link>
        ))}
      </nav>
      {/* 조건이 바뀌면 이전 목록과 오류가 남지 않도록 새로 만든다. */}
      <AuctionList key={`${filter}-${page}`} filter={filter} page={page} />
    </>
  );
}

function AuctionList({ filter, page }) {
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
  if (!result) return <p>불러오는 중...</p>;

  return (
    <>
      {result.auctions.length === 0 && <p>해당하는 경매가 없습니다.</p>}
      <ul className="auction-list">
        {result.auctions.map((auction) => (
          <li key={auction.id}>
            <Link to={`/auctions/${auction.id}`}>
              <AuctionImage imageUrl={auction.imageUrl} title={auction.title} />
              <strong>{auction.title}</strong>
              <span>
                {auction.currentPrice === null
                  ? `시작가 ${formatPrice(auction.startPrice)}`
                  : `현재가 ${formatPrice(auction.currentPrice)}`}
              </span>
              <small>
                {STATUS_LABEL[auction.status]} · 입찰 {auction.bidCount}회
              </small>
              <small>
                {auction.status === "SCHEDULED"
                  ? `시작 ${formatDateTime(auction.startAt)}`
                  : `마감 ${formatDateTime(auction.endAt)}`}
              </small>
            </Link>
          </li>
        ))}
      </ul>
      <nav className="pager">
        {page > 0 && <Link to={`/?filter=${filter}&page=${page - 1}`}>이전</Link>}
        {result.hasNext && (
          <Link to={`/?filter=${filter}&page=${page + 1}`}>다음</Link>
        )}
      </nav>
    </>
  );
}

export default HomePage;
