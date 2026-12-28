import { useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { placeBid } from "../api/auctions";
import { useAuth } from "../hooks/useAuth";
import { formatPrice } from "../utils/auction";

const QUICK_STEPS = [0, 5, 10];

function BidPanel({ auction, live, onBidAccepted }) {
  const { member } = useAuth();
  const location = useLocation();

  if (live.status === "SCHEDULED") {
    return <p className="notice">경매가 시작되면 입찰할 수 있습니다.</p>;
  }
  if (!member) {
    return (
      <Link
        className="button button-primary"
        to="/login"
        state={{ from: location.pathname }}
      >
        로그인하고 입찰하기
      </Link>
    );
  }
  if (member.role !== "BUYER") {
    return <p className="notice">구매자 계정으로 입찰할 수 있습니다.</p>;
  }
  return <BidForm auction={auction} live={live} onBidAccepted={onBidAccepted} />;
}

function BidForm({ auction, live, onBidAccepted }) {
  const { member, authFetch } = useAuth();
  const [price, setPrice] = useState("");
  const [myBidSeq, setMyBidSeq] = useState(null);
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const isHighest = live.highestBidderNickname === member.nickname;
  const isOutbid = !isHighest && myBidSeq !== null && live.bidSeq > myBidSeq;
  const isBelowMinimum = price !== "" && Number(price) < live.minBidPrice;

  const changePrice = (value) => {
    setPrice(value);
    setError("");
  };

  // 성공 여부는 서버가 정한다. 화면의 최소 금액은 이미 지난 값일 수 있어 입력을 막지는 않는다.
  const handleSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSubmitting(true);

    try {
      const bid = await placeBid(authFetch, auction.id, Number(price));
      setMyBidSeq(bid.bidSeq);
      setPrice("");
      // 서버가 확정한 값이다. 실시간 연결이 끊겨 있어도 내 입찰은 바로 보이게 한다.
      onBidAccepted({
        status: "ONGOING",
        currentPrice: bid.price,
        minBidPrice: bid.price + auction.minBidUnit,
        bidSeq: bid.bidSeq,
        highestBidderNickname: member.nickname,
      });
    } catch (err) {
      setError(
        err.code === "BID_PRICE_TOO_LOW"
          ? `입찰되지 않았습니다. 지금은 ${formatPrice(err.detail.minBidPrice)}부터 입찰할 수 있습니다.`
          : (err.errors?.[0]?.reason ?? err.message)
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className="bid-form" onSubmit={handleSubmit}>
      {isHighest && (
        <p className="notice notice-good" role="status">
          지금 내가 최고 입찰자입니다.
        </p>
      )}
      {isOutbid && (
        <p className="notice notice-bad" role="status">
          더 높은 입찰이 나왔습니다.
        </p>
      )}
      <label>
        입찰가
        <input
          type="number"
          inputMode="numeric"
          value={price}
          onChange={(e) => changePrice(e.target.value)}
          placeholder={`${live.minBidPrice.toLocaleString("ko-KR")}원부터`}
          min={1}
          max={1000000000000}
          required
        />
      </label>
      <div className="quick-bids">
        {QUICK_STEPS.map((step) => {
          const quickPrice = live.minBidPrice + step * auction.minBidUnit;
          return (
            <button
              key={step}
              type="button"
              className="button"
              onClick={() => changePrice(String(quickPrice))}
            >
              {formatPrice(quickPrice)}
            </button>
          );
        })}
      </div>
      {error ? (
        <p className="error" role="alert">
          {error}
        </p>
      ) : (
        isBelowMinimum && (
          <p className="hint">
            {formatPrice(live.minBidPrice)}부터 입찰할 수 있습니다.
          </p>
        )
      )}
      <button
        type="submit"
        className="button button-primary"
        disabled={submitting}
      >
        {submitting
          ? "입찰하는 중..."
          : price === ""
            ? "입찰하기"
            : `${formatPrice(Number(price))} 입찰하기`}
      </button>
    </form>
  );
}

export default BidPanel;
