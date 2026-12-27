-- FINOVA V6: notifications, receipts and audit logs.

CREATE TABLE notifications (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(30)  NOT NULL,
    title      VARCHAR(150) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    ref_type   VARCHAR(30)  NULL,                            -- e.g. BUDGET, DEBT_INSTALLMENT
    ref_id     BIGINT       NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at    DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_notif_user_read_time (user_id, is_read, created_at),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_notif_type CHECK (type IN ('BUDGET_ALERT','EMI_REMINDER','SUBSCRIPTION_REMINDER','BILL_REMINDER',
                                             'GOAL_PROGRESS','GOAL_COMPLETED','GROUP_SETTLEMENT','SYSTEM'))
) ENGINE=InnoDB;

CREATE TABLE notification_preferences (
    id      BIGINT      NOT NULL AUTO_INCREMENT,
    user_id BIGINT      NOT NULL,
    type    VARCHAR(30) NOT NULL,
    in_app  BOOLEAN     NOT NULL DEFAULT TRUE,
    email   BOOLEAN     NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notif_pref (user_id, type),
    CONSTRAINT fk_notifpref_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- OCR output is only a DRAFT. transaction_id stays NULL until the user reviews and confirms.
CREATE TABLE receipts (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    user_id            BIGINT        NOT NULL,
    transaction_id     BIGINT        NULL,
    original_filename  VARCHAR(255)  NOT NULL,
    stored_filename    VARCHAR(100)  NOT NULL,               -- random name; the original name is never used on disk
    content_type       VARCHAR(60)   NOT NULL,
    size_bytes         BIGINT        NOT NULL,
    sha256             CHAR(64)      NOT NULL,
    ocr_status         VARCHAR(20)   NOT NULL DEFAULT 'NOT_REQUESTED',
    extracted_merchant VARCHAR(120)  NULL,
    extracted_date     DATE          NULL,
    extracted_amount   DECIMAL(19,4) NULL,
    created_at         DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_receipt_stored (stored_filename),
    KEY idx_receipt_user (user_id, created_at),
    KEY idx_receipt_tx (transaction_id),
    CONSTRAINT fk_receipt_user FOREIGN KEY (user_id)        REFERENCES users (id)        ON DELETE CASCADE,
    CONSTRAINT fk_receipt_tx   FOREIGN KEY (transaction_id) REFERENCES transactions (id) ON DELETE SET NULL,
    CONSTRAINT ck_receipt_size CHECK (size_bytes > 0),
    CONSTRAINT ck_receipt_ocr  CHECK (ocr_status IN ('NOT_REQUESTED','PENDING','COMPLETED','FAILED'))
) ENGINE=InnoDB;

-- Append-only record of important actions. actor is kept as NULL if the user is later deleted.
CREATE TABLE audit_logs (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    actor_user_id BIGINT       NULL,
    action        VARCHAR(60)  NOT NULL,
    entity_type   VARCHAR(40)  NULL,
    entity_id     BIGINT       NULL,
    details       JSON         NULL,                         -- never store passwords or tokens here
    ip_address    VARCHAR(45)  NULL,
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_audit_actor_time (actor_user_id, created_at),
    KEY idx_audit_entity (entity_type, entity_id),
    KEY idx_audit_time (created_at),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB;
