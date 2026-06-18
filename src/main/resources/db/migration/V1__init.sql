-- Receipts that have been registered (only VALID, BALANCE_TOPPED_UP and DUPLICATE paths
-- write here). check_number is the Kaspi extTranId and is globally unique, which is what
-- enforces "a receipt can only be used once".
CREATE TABLE receipt (
    id             BIGSERIAL PRIMARY KEY,
    check_number   VARCHAR(64)   NOT NULL,
    user_id        VARCHAR(128)  NOT NULL,
    amount         NUMERIC(14, 2) NOT NULL,
    company_name   VARCHAR(512),
    iin_bin        VARCHAR(12),
    payment_method VARCHAR(128),
    sale_date      TIMESTAMPTZ,
    status         VARCHAR(64)   NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_receipt_check_number UNIQUE (check_number)
);

CREATE INDEX idx_receipt_user_id ON receipt (user_id);

-- Per-user running balance for partial-payment accumulation (use_balance flow).
CREATE TABLE user_balance (
    id         BIGSERIAL PRIMARY KEY,
    user_id    VARCHAR(128)   NOT NULL,
    balance    NUMERIC(14, 2) NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_balance_user_id UNIQUE (user_id)
);
