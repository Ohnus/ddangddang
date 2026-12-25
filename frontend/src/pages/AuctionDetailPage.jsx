import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { getAuction } from "../api/auctions";
import AuctionImage from "../components/AuctionImage";
import { formatDateTime, formatPrice, STATUS_LABEL } from "../utils/auction";

function AuctionDetailPage() {
  const { id } = useParams();
  // 다른 경매로 이동하면 이전 경매가 잠깐 보이지 않도록 새로 만든다.
  return <AuctionDetail key={id} id={id} />;
}

function AuctionDetail({ id }) {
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
  if (!auction) return <p>불러오는 중...</p>;

  return (
    <article className="auction-detail">
      <AuctionImage imageUrl={auction.imageUrl} title={auction.title} />
      <div>
        <h1>{auction.title}</h1>
        <dl>
          <dt>상태</dt>
          <dd>{STATUS_LABEL[auction.status]}</dd>
          <dt>현재가</dt>
          <dd>
            {auction.currentPrice === null
              ? "아직 입찰이 없습니다"
              : formatPrice(auction.currentPrice)}
          </dd>
          <dt>시작가</dt>
          <dd>{formatPrice(auction.startPrice)}</dd>
          <dt>최소 입찰 단위</dt>
          <dd>{formatPrice(auction.minBidUnit)}</dd>
          <dt>입찰</dt>
          <dd>{auction.bidCount}회</dd>
          <dt>시작</dt>
          <dd>{formatDateTime(auction.startAt)}</dd>
          <dt>마감</dt>
          <dd>{formatDateTime(auction.endAt)}</dd>
          <dt>판매자</dt>
          <dd>{auction.sellerNickname}</dd>
        </dl>
        <p className="description">{auction.description}</p>
      </div>
    </article>
  );
}

export default AuctionDetailPage;
