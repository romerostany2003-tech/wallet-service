CREATE TABLE accounts (
    id            BINARY(16)     NOT NULL,
    owner_id      BINARY(16)     NOT NULL,
    owner_type    VARCHAR(30)    NOT NULL,
    account_type  VARCHAR(30)    NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    balance       DECIMAL(19,4)  NOT NULL,
    status        VARCHAR(30)    NOT NULL,
    version       BIGINT         NOT NULL DEFAULT 0,
    created_at    DATETIME(6)    NOT NULL,
    updated_at    DATETIME(6)    NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT chk_accounts_balance_non_negative
        CHECK (balance >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;

CREATE TABLE wallet_transactions (
    id                BINARY(16)     NOT NULL,
    account_id        BINARY(16)     NOT NULL,
    idempotency_key   BINARY(16)     NOT NULL,
    direction         VARCHAR(10)    NOT NULL,
    amount            DECIMAL(19,4)  NOT NULL,
    resulting_balance DECIMAL(19,4)  NOT NULL,
    reference         VARCHAR(255)   NOT NULL,
    created_at        DATETIME(6)    NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT fk_transactions_account
        FOREIGN KEY (account_id)
        REFERENCES accounts(id),

    CONSTRAINT chk_transaction_amount
        CHECK (amount > 0),

    CONSTRAINT chk_transaction_balance
        CHECK (resulting_balance >= 0),

    CONSTRAINT chk_transaction_direction
        CHECK (direction IN ('CREDIT', 'DEBIT')),

    CONSTRAINT uk_transaction_idempotency
        UNIQUE (account_id, idempotency_key)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_wallet_transactions_account_created
    ON wallet_transactions(account_id, created_at DESC, id DESC);


CREATE TRIGGER prevent_wallet_transaction_update
BEFORE UPDATE ON wallet_transactions
FOR EACH ROW
SIGNAL SQLSTATE '45000'
SET MESSAGE_TEXT = 'Wallet transactions are immutable';


CREATE TRIGGER prevent_wallet_transaction_delete
BEFORE DELETE ON wallet_transactions
FOR EACH ROW
SIGNAL SQLSTATE '45000'
SET MESSAGE_TEXT = 'Wallet transactions are immutable';