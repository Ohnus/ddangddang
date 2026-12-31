-- 측정용 DB에 넣는 더미 데이터: 구매자 500명, 판매자 100명, 경매 1만 건, 입찰 10만 건
-- 회원 번호를 1,000,001부터 쓴다. Redis를 실제 서비스와 함께 쓰므로, 번호가 겹치면 실제 회원의 로그인이 풀린다.
SET SESSION cte_max_recursion_depth = 10000;
SET @now = NOW(6);

-- 비밀번호는 모두 password12
INSERT INTO member (member_id, member_email, member_pw, member_nickname, member_role, member_created_at, member_updated_at)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 600)
SELECT 1000000 + i, CONCAT('load', i, '@example.com'), '$2a$10$IGcLedM8Slxu7/ssfnSeT.Ba462tzNnSRiP70dkZbt4fzC/8Oh89i', CONCAT('load', i),
       IF(i <= 500, 'BUYER', 'SELLER'), @now, @now
FROM n;

-- 9,900건은 이미 낙찰된 경매, 100건은 진행 중인 경매. 모두 입찰이 10건씩 있다.
INSERT INTO auction (auction_id, seller_id, title, description, start_price, min_bid_unit, current_price,
                     highest_bidder_id, bid_count, status, start_at, end_at, version, created_at, updated_at)
WITH RECURSIVE n AS (SELECT 1 AS i UNION ALL SELECT i + 1 FROM n WHERE i < 10000)
SELECT i, 1000501 + i % 100, CONCAT('[더미] 물건 ', i), '부하 테스트용 더미 경매입니다.', 10000, 1000, 19000,
       1000001 + (i + 370) % 500, 10, IF(i <= 9900, 'SOLD', 'ONGOING'),
       @now - INTERVAL 1 DAY, IF(i <= 9900, @now - INTERVAL 1 HOUR, @now + INTERVAL 90 DAY), 10,
       @now - INTERVAL 1 DAY, @now - INTERVAL 1 HOUR
FROM n;

INSERT INTO bid (auction_id, bidder_id, price, bid_seq, created_at)
WITH RECURSIVE s AS (SELECT 1 AS seq UNION ALL SELECT seq + 1 FROM s WHERE seq < 10)
SELECT a.auction_id, 1000001 + (a.auction_id + s.seq * 37) % 500, 9000 + s.seq * 1000, s.seq,
       a.start_at + INTERVAL s.seq MINUTE
FROM auction a CROSS JOIN s
ORDER BY a.auction_id, s.seq;

ANALYZE TABLE member, auction, bid;
