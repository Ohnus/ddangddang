-- 앱이 뜰 때마다 실행된다. 여러 번 실행해도 안전하도록 IF NOT EXISTS만 쓴다.
-- MySQL은 CREATE INDEX IF NOT EXISTS를 지원하지 않으므로 인덱스는 CREATE TABLE 안에 선언한다.

CREATE TABLE IF NOT EXISTS member (
    member_id         BIGINT       NOT NULL AUTO_INCREMENT,
    member_email      VARCHAR(30)  NOT NULL,
    member_pw         VARCHAR(255) NOT NULL,
    member_nickname   VARCHAR(10)  NOT NULL,
    member_role       VARCHAR(20)  NOT NULL,
    member_created_at DATETIME(6)  NOT NULL,
    member_updated_at DATETIME(6)  NOT NULL,
    member_deleted_at DATETIME(6),
    PRIMARY KEY (member_id),
    CONSTRAINT uk_member_email UNIQUE (member_email),
    CONSTRAINT uk_member_nickname UNIQUE (member_nickname),
    CONSTRAINT ck_member_role CHECK (member_role IN ('BUYER', 'SELLER', 'ADMIN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 금액은 원 단위 정수다. current_price와 highest_bidder_id는 첫 입찰 전까지 NULL이다.
CREATE TABLE IF NOT EXISTS auction (
    auction_id        BIGINT        NOT NULL AUTO_INCREMENT,
    seller_id         BIGINT        NOT NULL,
    title             VARCHAR(100)  NOT NULL,
    description       VARCHAR(2000) NOT NULL,
    image_path        VARCHAR(255),            -- 사진 파일의 저장 위치(전체 URL이 아니다). 경매당 한 장
    start_price       BIGINT        NOT NULL,
    min_bid_unit      BIGINT        NOT NULL,
    current_price     BIGINT,
    highest_bidder_id BIGINT,                  -- 낙찰되면 이 회원이 낙찰자다
    bid_count         INT           NOT NULL,  -- 마지막으로 성공한 입찰의 순번(bid.bid_seq)과 같다
    status            VARCHAR(20)   NOT NULL,
    start_at          DATETIME(6)   NOT NULL,
    end_at            DATETIME(6)   NOT NULL,
    version           BIGINT        NOT NULL,  -- 낙관적 락용
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    PRIMARY KEY (auction_id),
    -- 상태별 목록 조회와 시작·마감 스케줄러가 대상을 찾을 때 쓴다.
    INDEX idx_auction_status_start_at (status, start_at),
    INDEX idx_auction_status_end_at (status, end_at),
    CONSTRAINT fk_auction_seller FOREIGN KEY (seller_id) REFERENCES member (member_id),
    CONSTRAINT fk_auction_highest_bidder FOREIGN KEY (highest_bidder_id) REFERENCES member (member_id),
    CONSTRAINT ck_auction_status CHECK (status IN ('SCHEDULED', 'ONGOING', 'SOLD', 'UNSOLD', 'CANCELED')),
    CONSTRAINT ck_auction_price CHECK (start_price > 0 AND min_bid_unit > 0),
    CONSTRAINT ck_auction_period CHECK (start_at < end_at),
    -- 입찰이 없으면 현재가와 최고 입찰자가 모두 비어 있고, 있으면 모두 채워져 있어야 한다.
    CONSTRAINT ck_auction_highest_bid CHECK (
        (bid_count = 0 AND current_price IS NULL AND highest_bidder_id IS NULL)
        OR (bid_count > 0 AND current_price IS NOT NULL AND highest_bidder_id IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 성공한 입찰만 저장한다. 실패는 응답으로 알리고 횟수는 메트릭으로 센다.
CREATE TABLE IF NOT EXISTS bid (
    bid_id     BIGINT      NOT NULL AUTO_INCREMENT,
    auction_id BIGINT      NOT NULL,
    bidder_id  BIGINT      NOT NULL,
    price      BIGINT      NOT NULL,
    bid_seq    INT         NOT NULL,  -- 경매별 처리 순번. 1부터 시작한다
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (bid_id),
    CONSTRAINT uk_bid_auction_seq UNIQUE (auction_id, bid_seq),
    CONSTRAINT fk_bid_auction FOREIGN KEY (auction_id) REFERENCES auction (auction_id),
    CONSTRAINT fk_bid_bidder FOREIGN KEY (bidder_id) REFERENCES member (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
