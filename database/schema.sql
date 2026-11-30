DROP SCHEMA IF EXISTS bankapp CASCADE;

CREATE SCHEMA bankapp;
-- Customers 
CREATE TABLE bankapp.customers (
	customer_id SERIAL PRIMARY KEY,
	username VARCHAR(50) UNIQUE NOT NULL,
	password_hash VARCHAR(255) NOT NULL,	-- not plain password
	first_name VARCHAR(100) NOT NULL,
	last_name VARCHAR(100) NOT NULL,
	email VARCHAR(255) UNIQUE NOT NULL,
	phone VARCHAR(30),
	address VARCHAR(255),
	created_at TIMESTAMP NOT NULL
);

-- Employees look customers up by name.
CREATE TABLE bankapp.employees (
	employee_id SERIAL PRIMARY KEY,
	username VARCHAR(50) UNIQUE NOT NULL,
	password_hash VARCHAR(255) NOT NULL,
	first_name VARCHAR(100) NOT NULL,
	last_name VARCHAR(100) NOT NULL,
	email VARCHAR(255) UNIQUE NOT NULL,
	created_at TIMESTAMP NOT NULL
);

-- Bank accounts
CREATE TABLE bankapp.accounts (
	account_id SERIAL PRIMARY KEY,
	customer_id INTEGER NOT NULL,
	account_type VARCHAR(10) NOT NULL CHECK (account_type IN ('CHECKING', 'SAVINGS')),
	balance NUMERIC(15,2) NOT NULL CHECK (balance >= 0),
	status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
	opened_at TIMESTAMP NOT NULL,
	CONSTRAINT accounts_customer_fk FOREIGN KEY (customer_id) REFERENCES bankapp.customers(customer_id)
);


-- Transactions 
CREATE TABLE bankapp.transactions (
	transaction_id SERIAL PRIMARY KEY,
	account_id INTEGER NOT NULL,
	transaction_type VARCHAR(15) NOT NULL CHECK (transaction_type IN
		('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_IN', 'TRANSFER_OUT', 'WIRE_IN', 'WIRE_OUT')),
	amount NUMERIC(15,2) NOT NULL CHECK (amount > 0),
	balance_after NUMERIC(15,2) NOT NULL CHECK (balance_after >= 0),
	counterparty_account_id INTEGER,
	initiated_by_employee_id INTEGER,
	description VARCHAR(255),
	created_at TIMESTAMP NOT NULL,
	CONSTRAINT transactions_account_fk FOREIGN KEY (account_id) REFERENCES bankapp.accounts(account_id),
	CONSTRAINT transactions_counterparty_fk FOREIGN KEY (counterparty_account_id) REFERENCES bankapp.accounts(account_id),
	CONSTRAINT transactions_employee_fk FOREIGN KEY (initiated_by_employee_id) REFERENCES bankapp.employees(employee_id)
);

-- Indexes for most common lookups

-- "show all of my accounts"
CREATE INDEX idx_accounts_customer_id ON bankapp.accounts (customer_id);
-- transaction history for one account
CREATE INDEX idx_transactions_account_id ON bankapp.transactions (account_id);
-- employees searching customers by last name
CREATE INDEX idx_customers_last_name ON bankapp.customers (last_name);

