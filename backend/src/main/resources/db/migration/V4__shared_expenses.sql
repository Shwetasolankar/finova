-- FINOVA V4: groups, shared expenses, splits and settlements.
-- Rule enforced in the service layer (and tested): SUM(expense_splits.amount) = shared_expenses.amount.
-- Group records involve other people, so user FKs here do NOT cascade: a user with group history
-- cannot be hard-deleted (they can deactivate the account) and other members' records never vanish.

CREATE TABLE finance_groups (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    created_by  BIGINT       NOT NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_group_creator (created_by),
    CONSTRAINT fk_group_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE=InnoDB;

CREATE TABLE group_members (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    group_id  BIGINT      NOT NULL,
    user_id   BIGINT      NOT NULL,
    role      VARCHAR(10) NOT NULL DEFAULT 'MEMBER',
    joined_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_member (group_id, user_id),
    KEY idx_member_user (user_id),
    CONSTRAINT fk_member_group FOREIGN KEY (group_id) REFERENCES finance_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_member_user  FOREIGN KEY (user_id)  REFERENCES users (id)          ON DELETE CASCADE,
    CONSTRAINT ck_member_role  CHECK (role IN ('OWNER','MEMBER'))
) ENGINE=InnoDB;

CREATE TABLE group_invitations (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    group_id   BIGINT       NOT NULL,
    email      VARCHAR(255) NOT NULL,
    token_hash CHAR(64)     NOT NULL,
    invited_by BIGINT       NOT NULL,
    status     VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    expires_at DATETIME(6)  NOT NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_invitation_token (token_hash),
    KEY idx_invitation_group (group_id, status),
    CONSTRAINT fk_invite_group FOREIGN KEY (group_id)   REFERENCES finance_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_invite_user  FOREIGN KEY (invited_by) REFERENCES users (id)          ON DELETE CASCADE,
    CONSTRAINT ck_invite_status CHECK (status IN ('PENDING','ACCEPTED','DECLINED','EXPIRED'))
) ENGINE=InnoDB;

CREATE TABLE shared_expenses (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    group_id     BIGINT        NOT NULL,
    paid_by      BIGINT        NOT NULL,                     -- who paid up front
    amount       DECIMAL(19,4) NOT NULL,
    description  VARCHAR(255)  NOT NULL,
    split_type   VARCHAR(12)   NOT NULL,
    expense_date DATE          NOT NULL,
    created_by   BIGINT        NOT NULL,
    created_at   DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_shared_group_date (group_id, expense_date),
    KEY idx_shared_paid_by (paid_by),
    CONSTRAINT fk_shared_group   FOREIGN KEY (group_id)   REFERENCES finance_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_shared_payer   FOREIGN KEY (paid_by)    REFERENCES users (id),
    CONSTRAINT fk_shared_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_shared_amount  CHECK (amount > 0),
    CONSTRAINT ck_shared_split   CHECK (split_type IN ('EQUAL','CUSTOM','PERCENTAGE'))
) ENGINE=InnoDB;

CREATE TABLE expense_splits (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    shared_expense_id BIGINT        NOT NULL,
    user_id           BIGINT        NOT NULL,                -- who owes this share
    amount            DECIMAL(19,4) NOT NULL,
    percentage        DECIMAL(7,4)  NULL,                    -- only for PERCENTAGE splits
    PRIMARY KEY (id),
    UNIQUE KEY uk_split_expense_user (shared_expense_id, user_id),
    KEY idx_split_user (user_id),
    CONSTRAINT fk_split_expense FOREIGN KEY (shared_expense_id) REFERENCES shared_expenses (id) ON DELETE CASCADE,
    CONSTRAINT fk_split_user    FOREIGN KEY (user_id)           REFERENCES users (id),
    CONSTRAINT ck_split_amount  CHECK (amount >= 0),
    CONSTRAINT ck_split_pct     CHECK (percentage IS NULL OR (percentage >= 0 AND percentage <= 100))
) ENGINE=InnoDB;

CREATE TABLE settlements (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    group_id     BIGINT        NOT NULL,
    from_user_id BIGINT        NOT NULL,                     -- the person paying back
    to_user_id   BIGINT        NOT NULL,                     -- the person receiving
    amount       DECIMAL(19,4) NOT NULL,
    note         VARCHAR(255)  NULL,
    settled_on   DATE          NOT NULL,
    created_at   DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_settle_group (group_id, settled_on),
    CONSTRAINT fk_settle_group FOREIGN KEY (group_id)     REFERENCES finance_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_settle_from  FOREIGN KEY (from_user_id) REFERENCES users (id),
    CONSTRAINT fk_settle_to    FOREIGN KEY (to_user_id)   REFERENCES users (id),
    CONSTRAINT ck_settle_amount CHECK (amount > 0),
    CONSTRAINT ck_settle_users  CHECK (from_user_id <> to_user_id)
) ENGINE=InnoDB;
