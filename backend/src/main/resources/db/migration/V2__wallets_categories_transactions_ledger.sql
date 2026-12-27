-- FINOVA V2: wallets, categories, transactions and the double-entry ledger.
--
-- Ledger rule: every money movement writes ledger_entries rows.
--   CREDIT = money INTO a wallet (balance goes up), DEBIT = money OUT of a wallet.
--   INCOME   -> 1 CREDIT on the wallet
--   EXPENSE  -> 1 DEBIT  on the wallet
--   TRANSFER -> 1 DEBIT on the source wallet + 1 CREDIT of the SAME amount on the target wallet
-- wallets.balance is a cached total that must equal SUM(credits) - SUM(debits) of the wallet.

CREATE TABLE wallets (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    user_id       BIGINT        NOT NULL,
    name          VARCHAR(80)   NOT NULL,
    type          VARCHAR(20)   NOT NULL,
    currency      CHAR(3)       NOT NULL DEFAULT 'INR',
    balance       DECIMAL(19,4) NOT NULL DEFAULT 0,
    credit_limit  DECIMAL(19,4) NULL,                       -- only for CREDIT_CARD
    archived      BOOLEAN       NOT NULL DEFAULT FALSE,
    version       BIGINT        NOT NULL DEFAULT 0,         -- optimistic locking (JPA @Version)
    created_at    DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_wallet_user_name (user_id, name),
    KEY idx_wallet_user (user_id, archived),
    CONSTRAINT fk_wallet_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_wallet_type CHECK (type IN ('CASH','BANK','UPI','CREDIT_CARD','CUSTOM')),
    -- Only credit cards may go negative; every other wallet can never be overdrawn.
    CONSTRAINT ck_wallet_balance CHECK (type = 'CREDIT_CARD' OR balance >= 0),
    CONSTRAINT ck_wallet_limit CHECK (credit_limit IS NULL OR credit_limit >= 0)
) ENGINE=InnoDB;

-- user_id NULL = default category shared by everybody (is_default = TRUE).
-- MySQL forbids CHECKs and generated columns on columns that have a cascading foreign key,
-- so default_key is built from is_default/kind/name only. It makes default names unique.
-- 'user_id IS NULL <=> is_default' is enforced by the service layer.
CREATE TABLE categories (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NULL,
    name       VARCHAR(60) NOT NULL,
    kind       VARCHAR(10) NOT NULL,
    icon       VARCHAR(40) NOT NULL DEFAULT 'tag',
    color      CHAR(7)     NOT NULL DEFAULT '#7C5CFF',
    is_default BOOLEAN     NOT NULL DEFAULT FALSE,
    archived   BOOLEAN     NOT NULL DEFAULT FALSE,
    default_key VARCHAR(80) AS (IF(is_default, CONCAT(kind, ':', name), NULL)) STORED,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_user_kind_name (user_id, kind, name),
    UNIQUE KEY uk_category_default (default_key),
    KEY idx_category_user (user_id),
    CONSTRAINT fk_category_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_category_kind CHECK (kind IN ('INCOME','EXPENSE')),
    CONSTRAINT ck_category_color CHECK (color REGEXP '^#[0-9A-Fa-f]{6}$')
) ENGINE=InnoDB;

CREATE TABLE transactions (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    user_id        BIGINT        NOT NULL,
    type           VARCHAR(10)   NOT NULL,
    wallet_id      BIGINT        NOT NULL,                  -- the wallet affected (source wallet for TRANSFER)
    to_wallet_id   BIGINT        NULL,                      -- target wallet, TRANSFER only
    category_id    BIGINT        NULL,
    amount         DECIMAL(19,4) NOT NULL,
    description    VARCHAR(255)  NULL,
    merchant       VARCHAR(120)  NULL,
    payment_method VARCHAR(30)   NULL,
    notes          TEXT          NULL,
    occurred_at    DATETIME(6)   NOT NULL,                  -- UTC instant; shown in the user's timezone
    deleted_at     DATETIME(6)   NULL,                      -- soft delete safeguard
    import_hash    CHAR(64)      NULL,                      -- duplicate detection for CSV imports
    created_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_tx_user_time (user_id, occurred_at),
    KEY idx_tx_user_type_time (user_id, type, occurred_at),
    KEY idx_tx_wallet_time (wallet_id, occurred_at),
    KEY idx_tx_category (category_id),
    KEY idx_tx_to_wallet (to_wallet_id),
    KEY idx_tx_user_hash (user_id, import_hash),
    CONSTRAINT fk_tx_user     FOREIGN KEY (user_id)      REFERENCES users (id)      ON DELETE CASCADE,
    -- No cascade on wallet FKs: the transfer CHECK below needs them, and wallets are archived, never deleted.
    CONSTRAINT fk_tx_wallet   FOREIGN KEY (wallet_id)    REFERENCES wallets (id),
    CONSTRAINT fk_tx_towallet FOREIGN KEY (to_wallet_id) REFERENCES wallets (id),
    CONSTRAINT fk_tx_category FOREIGN KEY (category_id)  REFERENCES categories (id) ON DELETE SET NULL,
    CONSTRAINT ck_tx_type   CHECK (type IN ('INCOME','EXPENSE','TRANSFER')),
    CONSTRAINT ck_tx_amount CHECK (amount > 0),
    CONSTRAINT ck_tx_transfer CHECK (
        (type = 'TRANSFER' AND to_wallet_id IS NOT NULL AND to_wallet_id <> wallet_id)
        OR (type <> 'TRANSFER' AND to_wallet_id IS NULL))
) ENGINE=InnoDB;

CREATE TABLE ledger_entries (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    transaction_id BIGINT        NOT NULL,
    wallet_id      BIGINT        NOT NULL,
    entry_type     VARCHAR(6)    NOT NULL,
    amount         DECIMAL(19,4) NOT NULL,
    balance_after  DECIMAL(19,4) NOT NULL,                   -- wallet balance right after this entry (audit trail)
    created_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_ledger_tx (transaction_id),
    KEY idx_ledger_wallet_time (wallet_id, created_at),
    CONSTRAINT fk_ledger_tx     FOREIGN KEY (transaction_id) REFERENCES transactions (id) ON DELETE CASCADE,
    CONSTRAINT fk_ledger_wallet FOREIGN KEY (wallet_id)      REFERENCES wallets (id)      ON DELETE CASCADE,
    CONSTRAINT ck_ledger_type   CHECK (entry_type IN ('DEBIT','CREDIT')),
    CONSTRAINT ck_ledger_amount CHECK (amount > 0)
) ENGINE=InnoDB;
