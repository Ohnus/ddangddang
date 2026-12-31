-- 측정에 쓴 경매마다 정합성을 검사한다. 성공 응답 수와 저장된 입찰 수의 비교는 run.mjs가 한다.
WITH target AS (
    SELECT * FROM auction WHERE title LIKE '[측정]%'
), numbered AS (
    SELECT b.*, LAG(b.price) OVER (PARTITION BY b.auction_id ORDER BY b.bid_seq) AS prev_price
    FROM bid b JOIN target t ON t.auction_id = b.auction_id
), checked AS (
    SELECT t.auction_id, t.title, t.status, t.bid_count,
           COUNT(n.bid_id) AS saved,
           -- 1. 매번 직전가 + 최소 입찰 단위 이상인가 (첫 입찰은 시작가 이상)
           COALESCE(SUM(n.price < COALESCE(n.prev_price + t.min_bid_unit, t.start_price)), 0) AS price_errors,
           -- 2. 경매의 현재가와 최고 입찰자가 마지막 순번의 입찰과 같은가
           COALESCE(SUM(n.bid_seq = t.bid_count AND n.price = t.current_price AND n.bidder_id = t.highest_bidder_id), 0) AS last_matched,
           -- 3. 마감 처리된 뒤에 저장된 입찰이 있는가
           COALESCE(SUM(t.status = 'SOLD' AND n.created_at > t.updated_at), 0) AS after_close
    FROM target t LEFT JOIN numbered n ON n.auction_id = t.auction_id
    GROUP BY t.auction_id
)
SELECT auction_id AS 경매, title AS 제목, status AS 상태, bid_count AS 순번, saved AS `저장된 입찰`,
       price_errors AS `가격 오류`, after_close AS `마감 후 입찰`,
       IF(saved = bid_count AND price_errors = 0 AND after_close = 0 AND (bid_count = 0 OR last_matched = 1), '정상', '문제') AS 판정
FROM checked
ORDER BY auction_id;
