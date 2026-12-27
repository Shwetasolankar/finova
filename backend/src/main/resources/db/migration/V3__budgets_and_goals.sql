-- FINOVA V3: budgets and savings goals.

CREATE TABLE budgets (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NOT NULL,
    category_id BIGINT        NULL,                          -- NULL = overall budget for all expenses
    period      VARCHAR(10)   NOT NULL,
    amount      DECIMAL(19,4) NOT NULL,
    start_date  DATE          NOT NULL,
    rollover    BOOLEAN       NOT NULL DEFAULT FALSE,        -- optional: unused amount carries to next period
    active      BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at  DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_budget_user (user_id, active),
    KEY idx_budget_category (category_id),
    CONSTRAINT fk_budget_user     FOREIGN KEY (user_id)     REFERENCES users (id)      ON DELETE CASCADE,
    CONSTRAINT fk_budget_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE CASCADE,
    CONSTRAINT ck_budget_period   CHECK (period IN ('WEEKLY','MONTHLY','YEARLY')),
    CONSTRAINT ck_budget_amount   CHECK (amount > 0)
) ENGINE=InnoDB;

-- Warning thresholds per budget, e.g. 50, 75, 90, 100 (percent of the budget spent).
CREATE TABLE budget_thresholds (
    budget_id BIGINT   NOT NULL,
    percent   SMALLINT NOT NULL,
    PRIMARY KEY (budget_id, percent),
    CONSTRAINT fk_threshold_budget FOREIGN KEY (budget_id) REFERENCES budgets (id) ON DELETE CASCADE,
    CONSTRAINT ck_threshold_percent CHECK (percent BETWEEN 1 AND 200)
) ENGINE=InnoDB;

-- Remembers which alerts were already sent in a period so users are not spammed.
CREATE TABLE budget_alert_log (
    budget_id    BIGINT      NOT NULL,
    period_start DATE        NOT NULL,
    percent      SMALLINT    NOT NULL,
    sent_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (budget_id, period_start, percent),
    CONSTRAINT fk_alertlog_budget FOREIGN KEY (budget_id) REFERENCES budgets (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE savings_goals (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    user_id        BIGINT        NOT NULL,
    name           VARCHAR(100)  NOT NULL,
    target_amount  DECIMAL(19,4) NOT NULL,
    current_amount DECIMAL(19,4) NOT NULL DEFAULT 0,         -- cached sum of contributions - withdrawals
    target_date    DATE          NULL,
    status         VARCHAR(12)   NOT NULL DEFAULT 'ACTIVE',
    created_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    completed_at   DATETIME(6)   NULL,
    PRIMARY KEY (id),
    KEY idx_goal_user (user_id, status),
    CONSTRAINT fk_goal_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_goal_target  CHECK (target_amount > 0),
    CONSTRAINT ck_goal_current CHECK (current_amount >= 0),
    CONSTRAINT ck_goal_status  CHECK (status IN ('ACTIVE','COMPLETED','CANCELLED'))
) ENGINE=InnoDB;

CREATE TABLE savings_contributions (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    goal_id    BIGINT        NOT NULL,
    type       VARCHAR(12)   NOT NULL,
    amount     DECIMAL(19,4) NOT NULL,
    wallet_id  BIGINT        NULL,                           -- optional source/destination wallet
    note       VARCHAR(255)  NULL,
    created_at DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_contrib_goal_time (goal_id, created_at),
    CONSTRAINT fk_contrib_goal   FOREIGN KEY (goal_id)   REFERENCES savings_goals (id) ON DELETE CASCADE,
    CONSTRAINT fk_contrib_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id)       ON DELETE SET NULL,
    CONSTRAINT ck_contrib_type   CHECK (type IN ('CONTRIBUTION','WITHDRAWAL')),
    CONSTRAINT ck_contrib_amount CHECK (amount > 0)
) ENGINE=InnoDB;
