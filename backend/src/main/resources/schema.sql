-- 篮球场地预约管理系统 数据库结构（H2 MySQL 模式 / MySQL 8 通用）

CREATE TABLE IF NOT EXISTS sys_user (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    username     VARCHAR(32)   NOT NULL UNIQUE,
    password     VARCHAR(100)  NOT NULL,
    nickname     VARCHAR(32)   NOT NULL,
    phone        VARCHAR(20),
    avatar_color VARCHAR(16),
    role         VARCHAR(10)   NOT NULL DEFAULT 'USER',
    credit_score INT           NOT NULL DEFAULT 100,
    balance      DECIMAL(10,2) NOT NULL DEFAULT 0,
    status       INT           NOT NULL DEFAULT 1,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS court (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(50)   NOT NULL,
    court_type    VARCHAR(10)   NOT NULL,
    floor_type    VARCHAR(20),
    location      VARCHAR(100),
    description   VARCHAR(500),
    features      VARCHAR(200),
    price         DECIMAL(10,2) NOT NULL,
    peak_price    DECIMAL(10,2) NOT NULL,
    open_hour     INT           NOT NULL DEFAULT 8,
    close_hour    INT           NOT NULL DEFAULT 22,
    capacity      INT           NOT NULL DEFAULT 10,
    theme_color   VARCHAR(16),
    status        VARCHAR(10)   NOT NULL DEFAULT 'OPEN',
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS booking (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no      VARCHAR(32)   NOT NULL UNIQUE,
    user_id       BIGINT        NOT NULL,
    court_id      BIGINT        NOT NULL,
    book_date     DATE          NOT NULL,
    start_hour    INT           NOT NULL,
    end_hour      INT           NOT NULL,
    amount        DECIMAL(10,2) NOT NULL,
    refund_amount DECIMAL(10,2),
    status        VARCHAR(16)   NOT NULL,
    checkin_code  VARCHAR(16)   NOT NULL,
    remark        VARCHAR(200),
    reviewed      INT           NOT NULL DEFAULT 0,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    checkin_at    TIMESTAMP NULL DEFAULT NULL,
    cancel_at     TIMESTAMP NULL DEFAULT NULL,
    INDEX idx_booking_user (user_id),
    INDEX idx_booking_court_date (court_id, book_date)
);

-- 时段占用表：每个被预约的小时一行，唯一约束从数据库层面杜绝重复预约
CREATE TABLE IF NOT EXISTS booking_slot (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id  BIGINT NOT NULL,
    court_id    BIGINT NOT NULL,
    book_date   DATE   NOT NULL,
    slot_hour   INT    NOT NULL,
    CONSTRAINT uk_slot UNIQUE (court_id, book_date, slot_hour)
);

CREATE TABLE IF NOT EXISTS review (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id  BIGINT        NOT NULL UNIQUE,
    user_id     BIGINT        NOT NULL,
    court_id    BIGINT        NOT NULL,
    rating      INT           NOT NULL,
    content     VARCHAR(500),
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notice (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(100)  NOT NULL,
    content     VARCHAR(2000) NOT NULL,
    pinned      INT           NOT NULL DEFAULT 0,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS credit_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    delta       INT           NOT NULL,
    score_after INT           NOT NULL,
    reason      VARCHAR(100)  NOT NULL,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS wallet_log (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT        NOT NULL,
    amount        DECIMAL(10,2) NOT NULL,
    balance_after DECIMAL(10,2) NOT NULL,
    log_type      VARCHAR(10)   NOT NULL,
    remark        VARCHAR(100),
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS money_receipt (
    actor_id      BIGINT NOT NULL,
    request_id    VARCHAR(36) NOT NULL,
    fingerprint   CHAR(64) NOT NULL,
    response_json TEXT NOT NULL,
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (actor_id, request_id)
);
