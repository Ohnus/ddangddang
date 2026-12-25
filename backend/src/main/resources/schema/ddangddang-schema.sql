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
