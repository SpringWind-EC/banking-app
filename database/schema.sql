BEGIN;

-- Customers 
CREATE TABLE customers (
    customer_id BIGINT  GENERATED ALWAYS AS IDENTITY,
    username    VARCHAR(50)  NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    first_name  VARCHAR(100) NOT NULL,
    last_name   VARCHAR(100) NOT NULL,
    email   VARCHAR(255) NOT NULL,
    phone   VARCHAR(30),
    address VARCHAR(255),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_customers PRIMARY KEY (customer_id),
    CONSTRAINT uq_customers_username UNIQUE (username),
    CONSTRAINT uq_customers_email   UNIQUE (email),
    CONSTRAINT ck_customers_username CHECK (length(trim(username)) >= 3),
    CONSTRAINT ck_customers_email   CHECK (email LIKE '%_@_%'),
    CONSTRAINT ck_customers_names   CHECK (length(trim(first_name)) > 0 AND length(trim(last_name)) > 0)
);

-- Employees look customers up by name.
CREATE INDEX ix_customers_last_first ON customers (lower(last_name), lower(first_name));

CREATE TABLE employees (
    employee_id BIGINT  GENERATED ALWAYS AS IDENTITY,
    username    VARCHAR(50)  NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    first_name  VARCHAR(100) NOT NULL,
    last_name   VARCHAR(100) NOT NULL,
    email   VARCHAR(255) NOT NULL,
    active  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_employees          PRIMARY KEY (employee_id),
    CONSTRAINT uq_employees_username UNIQUE (username),
    CONSTRAINT uq_employees_email    UNIQUE (email),
    CONSTRAINT ck_employees_username CHECK (length(trim(username)) >= 3),
    CONSTRAINT ck_employees_email    CHECK (email LIKE '%_@_%')
);

-- Bank accounts
CREATE TABLE accounts (
    account_id  BIGINT  GENERATED ALWAYS AS IDENTITY,
    customer_id BIGINT  NOT NULL,
    account_type    VARCHAR(10) NOT NULL,
    balance NUMERIC(15,2) NOT NULL DEFAULT 0,
    status  VARCHAR(10) NOT NULL DEFAULT 'ACTIVE',
    opened_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at   TIMESTAMPTZ,

    CONSTRAINT pk_accounts  PRIMARY KEY (account_id),
    CONSTRAINT fk_accounts_customer FOREIGN KEY (customer_id)
                                      REFERENCES customers (customer_id) ON DELETE RESTRICT,
    CONSTRAINT ck_accounts_type CHECK (account_type IN ('CHECKING', 'SAVINGS')),
    CONSTRAINT ck_accounts_status   CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    -- No overdrafts, ever (US-12). Last line of defence behind the service + DAO checks.
    CONSTRAINT ck_accounts_balance  CHECK (balance >= 0),
    -- A closed account must be empty and must record when it was closed.
    CONSTRAINT ck_accounts_closed_empty CHECK (status <> 'CLOSED' OR balance = 0),
    CONSTRAINT ck_accounts_closed_at  CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL))
);

CREATE INDEX ix_accounts_customer ON accounts (customer_id);

-- Transactions 
CREATE TABLE transactions (
    transaction_id  BIGINT  GENERATED ALWAYS AS IDENTITY,
    account_id  BIGINT  NOT NULL,
    transaction_type    VARCHAR(15) NOT NULL,
    amount  NUMERIC(15,2) NOT NULL,
    balance_after   NUMERIC(15,2) NOT NULL,
    counterparty_account_id BIGINT,
    transfer_ref    UUID,
    initiated_by_employee_id  BIGINT,          
    description VARCHAR(255),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT pk_transactions  PRIMARY KEY (transaction_id),
    CONSTRAINT fk_transactions_account  FOREIGN KEY (account_id)
                                            REFERENCES accounts (account_id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_counterparty FOREIGN KEY (counterparty_account_id)
                                            REFERENCES accounts (account_id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_employee FOREIGN KEY (initiated_by_employee_id)
                                            REFERENCES employees (employee_id) ON DELETE RESTRICT,
    CONSTRAINT ck_transactions_type CHECK (transaction_type IN
                                            ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_IN', 'TRANSFER_OUT', 'WIRE_IN', 'WIRE_OUT')),
    CONSTRAINT ck_transactions_amount   CHECK (amount > 0),
    CONSTRAINT ck_transactions_balance  CHECK (balance_after >= 0),
    CONSTRAINT ck_transactions_not_self CHECK (counterparty_account_id IS NULL OR counterparty_account_id <> account_id),
    -- Transfer/wire legs must name the other account and share a transfer_ref;
    -- deposits/withdrawals must not.
    CONSTRAINT ck_transactions_transfer_shape CHECK (
        (transaction_type IN ('TRANSFER_IN', 'TRANSFER_OUT', 'WIRE_IN', 'WIRE_OUT')
            AND counterparty_account_id IS NOT NULL AND transfer_ref IS NOT NULL)
     OR (transaction_type IN ('DEPOSIT', 'WITHDRAWAL')
            AND counterparty_account_id IS NULL AND transfer_ref IS NULL)
    ),
    -- Wire transfers are employee-only (US-22).
    CONSTRAINT ck_transactions_wire_employee CHECK (
        transaction_type NOT IN ('WIRE_IN', 'WIRE_OUT') OR initiated_by_employee_id IS NOT NULL
    )
);

-- Transaction history, newest first, filtered by date (US-16, US-17).
CREATE INDEX ix_transactions_account_created ON transactions (account_id, created_at DESC, transaction_id DESC);
-- Find both legs of a transfer.
CREATE INDEX ix_transactions_transfer_ref   ON transactions (transfer_ref) WHERE transfer_ref IS NOT NULL;
-- "What did this employee do?"
CREATE INDEX ix_transactions_employee   ON transactions (initiated_by_employee_id) WHERE initiated_by_employee_id IS NOT NULL;

COMMIT;
