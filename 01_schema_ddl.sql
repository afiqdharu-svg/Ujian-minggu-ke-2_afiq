-- 01_schema_ddl.sql
-- Modul 11: Core Banking Fraud & Audit Trail Database Testing
-- DDL untuk tabel customers, accounts, dan transactions pada core_banking_db

CREATE TABLE IF NOT EXISTS customers (
    customer_id BIGSERIAL PRIMARY KEY,
    cif_number VARCHAR(16) NOT NULL UNIQUE,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    phone_number VARCHAR(20) NOT NULL,
    id_card_number VARCHAR(16) NOT NULL UNIQUE,
    status VARCHAR(20) DEFAULT 'ACTIVE' NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_customer_status CHECK (status IN ('ACTIVE', 'BLOCKED', 'DORMANT'))
);

CREATE TABLE IF NOT EXISTS accounts (
    account_number VARCHAR(20) PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    product_type VARCHAR(20) DEFAULT 'SAVINGS' NOT NULL,
    balance NUMERIC(15, 2) DEFAULT 0.00 NOT NULL,
    currency VARCHAR(3) DEFAULT 'IDR' NOT NULL,
    status VARCHAR(20) DEFAULT 'ACTIVE' NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_account_balance_positive CHECK (balance >= 0.00),
    CONSTRAINT chk_account_status CHECK (status IN ('ACTIVE', 'BLOCKED', 'CLOSED')),
    CONSTRAINT fk_accounts_customer FOREIGN KEY (customer_id) REFERENCES customers(customer_id)
);

CREATE TABLE IF NOT EXISTS transactions (
    transaction_id BIGSERIAL PRIMARY KEY,
    reference_number VARCHAR(30) NOT NULL UNIQUE,
    source_account VARCHAR(20) NOT NULL,
    destination_account VARCHAR(20) NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    admin_fee NUMERIC(10, 2) DEFAULT 0.00 NOT NULL,
    channel VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    failure_reason VARCHAR(150),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_trx_amount CHECK (amount > 0.00),
    CONSTRAINT chk_trx_channel CHECK (channel IN ('MOBILE_BANKING', 'ATM', 'INTERNET_BANKING')),
    CONSTRAINT chk_trx_diff_acc CHECK (source_account <> destination_account),
    CONSTRAINT chk_trx_fee CHECK (admin_fee >= 0.00),
    CONSTRAINT chk_trx_status CHECK (status IN ('SUCCESS', 'FAILED', 'PENDING')),
    CONSTRAINT fk_trx_source FOREIGN KEY (source_account) REFERENCES accounts(account_number),
    CONSTRAINT fk_trx_destination FOREIGN KEY (destination_account) REFERENCES accounts(account_number)
);
