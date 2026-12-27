-- FINOVA V5: debts, EMI installments and subscriptions.
-- interest_method: SIMPLE (interest = principal * rate * time) or REDUCING_BALANCE (standard EMI formula).
-- The calculation is documented in docs/DATABASE.md and implemented in Phase 10.

CREATE TABLE debts (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    user_id             BIGINT        NOT NULL,
    direction           VARCHAR(10)   NOT NULL,              -- LENT = others owe me, BORROWED = I owe others
    counterparty_name   VARCHAR(120)  NOT NULL,
    counterparty_type   VARCHAR(15)   NOT NULL DEFAULT 'PERSON',
    principal           DECIMAL(19,4) NOT NULL,
    annual_rate_percent DECIMAL(7,4)  NOT NULL DEFAULT 0,
    interest_method     VARCHAR(20)   NOT NULL DEFAULT 'REDUCING_BALANCE',
    start_date          DATE          NOT NULL,
    due_date            DATE          NULL,
    tenure_months       INT           NULL,
    emi_amount          DECIMAL(19,4) NULL,
    outstanding_balance DECIMAL(19,4) NOT NULL,
    status              VARCHAR(10)   NOT NULL DEFAULT 'ACTIVE',
    notes               VARCHAR(500)  NULL,
    created_at          DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_debt_user_status (user_id, status),
    KEY idx_debt_due (due_date),
    CONSTRAINT fk_debt_user      FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_debt_direction CHECK (direction IN ('LENT','BORROWED')),
    CONSTRAINT ck_debt_cptype    CHECK (counterparty_type IN ('PERSON','ORGANIZATION')),
    CONSTRAINT ck_debt_method    CHECK (interest_method IN ('SIMPLE','REDUCING_BALANCE')),
    CONSTRAINT ck_debt_principal CHECK (principal > 0),
    CONSTRAINT ck_debt_rate      CHECK (annual_rate_percent >= 0 AND annual_rate_percent <= 100),
    CONSTRAINT ck_debt_outstanding CHECK (outstanding_balance >= 0),
    CONSTRAINT ck_debt_status    CHECK (status IN ('ACTIVE','COMPLETED'))
) ENGINE=InnoDB;

CREATE TABLE debt_installments (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    debt_id             BIGINT        NOT NULL,
    installment_no      INT           NOT NULL,
    due_date            DATE          NOT NULL,
    principal_component DECIMAL(19,4) NOT NULL,
    interest_component  DECIMAL(19,4) NOT NULL,
    total_amount        DECIMAL(19,4) NOT NULL,
    status              VARCHAR(10)   NOT NULL DEFAULT 'PENDING',
    PRIMARY KEY (id),
    UNIQUE KEY uk_installment (debt_id, installment_no),
    KEY idx_installment_due (due_date, status),
    CONSTRAINT fk_installment_debt FOREIGN KEY (debt_id) REFERENCES debts (id) ON DELETE CASCADE,
    CONSTRAINT ck_installment_amounts CHECK (principal_component >= 0 AND interest_component >= 0 AND total_amount > 0),
    CONSTRAINT ck_installment_status CHECK (status IN ('PENDING','PAID','OVERDUE'))
) ENGINE=InnoDB;

CREATE TABLE debt_payments (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    debt_id        BIGINT        NOT NULL,
    installment_id BIGINT        NULL,
    amount         DECIMAL(19,4) NOT NULL,
    paid_on        DATE          NOT NULL,
    wallet_id      BIGINT        NULL,
    note           VARCHAR(255)  NULL,
    created_at     DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_dpay_debt (debt_id, paid_on),
    CONSTRAINT fk_dpay_debt        FOREIGN KEY (debt_id)        REFERENCES debts (id)             ON DELETE CASCADE,
    CONSTRAINT fk_dpay_installment FOREIGN KEY (installment_id) REFERENCES debt_installments (id) ON DELETE SET NULL,
    CONSTRAINT fk_dpay_wallet      FOREIGN KEY (wallet_id)      REFERENCES wallets (id)           ON DELETE SET NULL,
    CONSTRAINT ck_dpay_amount      CHECK (amount > 0)
) ENGINE=InnoDB;

CREATE TABLE subscriptions (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    user_id              BIGINT        NOT NULL,
    name                 VARCHAR(100)  NOT NULL,
    amount               DECIMAL(19,4) NOT NULL,
    billing_cycle        VARCHAR(10)   NOT NULL,
    custom_interval_days INT           NULL,                 -- required when billing_cycle = CUSTOM
    next_renewal_date    DATE          NOT NULL,
    status               VARCHAR(10)   NOT NULL DEFAULT 'ACTIVE',
    category_id          BIGINT        NULL,
    wallet_id            BIGINT        NULL,
    reminder_days_before INT           NOT NULL DEFAULT 3,
    cancelled_at         DATETIME(6)   NULL,
    created_at           DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at           DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_sub_user_status (user_id, status),
    KEY idx_sub_renewal (next_renewal_date, status),
    CONSTRAINT fk_sub_user     FOREIGN KEY (user_id)     REFERENCES users (id)      ON DELETE CASCADE,
    CONSTRAINT fk_sub_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE SET NULL,
    CONSTRAINT fk_sub_wallet   FOREIGN KEY (wallet_id)   REFERENCES wallets (id)    ON DELETE SET NULL,
    CONSTRAINT ck_sub_amount   CHECK (amount > 0),
    CONSTRAINT ck_sub_cycle    CHECK (billing_cycle IN ('WEEKLY','MONTHLY','YEARLY','CUSTOM')),
    CONSTRAINT ck_sub_custom   CHECK ((billing_cycle = 'CUSTOM' AND COALESCE(custom_interval_days, 0) > 0)
                                      OR (billing_cycle <> 'CUSTOM' AND custom_interval_days IS NULL)),
    CONSTRAINT ck_sub_status   CHECK (status IN ('ACTIVE','CANCELLED')),
    CONSTRAINT ck_sub_reminder CHECK (reminder_days_before BETWEEN 0 AND 60)
) ENGINE=InnoDB;

CREATE TABLE subscription_history (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    subscription_id BIGINT        NOT NULL,
    event_type      VARCHAR(20)   NOT NULL,
    amount          DECIMAL(19,4) NULL,
    occurred_on     DATE          NOT NULL,
    note            VARCHAR(255)  NULL,
    created_at      DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_subhist_sub (subscription_id, occurred_on),
    CONSTRAINT fk_subhist_sub FOREIGN KEY (subscription_id) REFERENCES subscriptions (id) ON DELETE CASCADE,
    CONSTRAINT ck_subhist_event CHECK (event_type IN ('CREATED','RENEWED','PRICE_CHANGED','CANCELLED','REACTIVATED'))
) ENGINE=InnoDB;
