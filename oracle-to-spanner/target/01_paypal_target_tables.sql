-- ============================================================================
-- Spanner Target DDL: PayPal Payments Use Case (11 Tables, 10-14 Columns Each)
-- Prefix: pp_ (PayPal)
-- Data Types: STRING, INT64, FLOAT64, NUMERIC, BOOL, DATE, TIMESTAMP, BYTES, JSON
-- ============================================================================

-- 1. 1:1 <- pp_wallets
CREATE TABLE pp_wallet_accounts (
    wallet_id         STRING(36) NOT NULL,
    account_uuid      BYTES(16) NOT NULL,
    owner_email       STRING(255) NOT NULL,
    owner_name        STRING(150) NOT NULL,
    country_code      STRING(2) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    balance_amount    NUMERIC NOT NULL,
    reserved_amount   NUMERIC NOT NULL,
    daily_limit       NUMERIC NOT NULL,
    kyc_level         INT64 NOT NULL,
    is_verified       BOOL NOT NULL,
    wallet_status     STRING(20) NOT NULL,
    last_activity_dt  DATE,
    created_at        TIMESTAMP NOT NULL
) PRIMARY KEY (wallet_id);

-- 2. 1:1 <- pp_payment_methods
CREATE TABLE pp_funding_instruments (
    method_id         STRING(36) NOT NULL,
    wallet_id         STRING(36) NOT NULL,
    method_type       STRING(30) NOT NULL,
    provider_name     STRING(60) NOT NULL,
    masked_number     STRING(32),
    billing_zip       STRING(16),
    expiry_date       DATE,
    is_default        BOOL NOT NULL,
    is_active         BOOL NOT NULL,
    risk_score        FLOAT64 NOT NULL,
    verification_meta JSON,
    created_at        TIMESTAMP NOT NULL
) PRIMARY KEY (method_id);

-- 3. 1:N <- pp_payout_batches (header)
CREATE TABLE pp_payout_headers (
    batch_id          STRING(36) NOT NULL,
    merchant_id       STRING(36) NOT NULL,
    total_amount      NUMERIC NOT NULL,
    fee_total         NUMERIC NOT NULL,
    item_count        INT64 NOT NULL,
    currency_code     STRING(3) NOT NULL,
    payout_rail       STRING(30) NOT NULL,
    batch_status      STRING(20) NOT NULL,
    settlement_date   DATE NOT NULL,
    metadata          JSON
) PRIMARY KEY (batch_id);

-- 4. 1:N <- pp_payout_batches (audit trail)
CREATE TABLE pp_payout_audit_trail (
    batch_id          STRING(36) NOT NULL,
    initiated_by      STRING(120) NOT NULL,
    approved_by       STRING(120),
    audit_status      STRING(20) NOT NULL,
    payout_rail       STRING(30) NOT NULL,
    total_amount      NUMERIC NOT NULL,
    currency_code     STRING(3) NOT NULL,
    notes             STRING(MAX),
    audit_payload     JSON,
    initiated_at      TIMESTAMP NOT NULL
) PRIMARY KEY (batch_id, initiated_at);

-- 5. 1:N <- pp_merchant_invoices (record)
CREATE TABLE pp_invoice_records (
    invoice_id        STRING(36) NOT NULL,
    merchant_id       STRING(36) NOT NULL,
    invoice_number    STRING(40) NOT NULL,
    customer_email    STRING(255) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    subtotal_amount   NUMERIC NOT NULL,
    discount_amount   NUMERIC NOT NULL,
    invoice_status    STRING(20) NOT NULL,
    due_date          DATE NOT NULL,
    memo_text         STRING(MAX),
    issued_at         TIMESTAMP NOT NULL
) PRIMARY KEY (invoice_id);

-- 6. 1:N <- pp_merchant_invoices (tax line)
CREATE TABLE pp_invoice_tax_lines (
    invoice_id        STRING(36) NOT NULL,
    tax_jurisdiction  STRING(64) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    tax_amount        NUMERIC NOT NULL,
    tax_rate_pct      FLOAT64 NOT NULL,
    subtotal_amount   NUMERIC NOT NULL,
    invoice_status    STRING(20) NOT NULL,
    tax_breakdown     JSON,
    due_date          DATE NOT NULL,
    issued_at         TIMESTAMP NOT NULL
) PRIMARY KEY (invoice_id, tax_jurisdiction);

-- 7. N:1 <- pp_chargeback_claims + pp_chargeback_evidence
CREATE TABLE pp_dispute_cases (
    claim_id          STRING(36) NOT NULL,
    transaction_ref   STRING(36) NOT NULL,
    merchant_id       STRING(36) NOT NULL,
    reason_code       STRING(50) NOT NULL,
    network_name      STRING(30) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    disputed_amount   NUMERIC NOT NULL,
    claim_status      STRING(20) NOT NULL,
    is_fraud_suspected BOOL NOT NULL,
    evidence_id       STRING(36),
    document_type     STRING(50),
    document_url      STRING(512),
    evidence_payload  JSON,
    respond_by_date   DATE NOT NULL,
    opened_at         TIMESTAMP NOT NULL
) PRIMARY KEY (claim_id);

-- 8. N:1 <- pp_fx_quotes + pp_fx_rate_tiers
CREATE TABLE pp_currency_conversions (
    quote_id          STRING(36) NOT NULL,
    base_currency     STRING(3) NOT NULL,
    quote_currency    STRING(3) NOT NULL,
    spot_rate         NUMERIC NOT NULL,
    inverse_rate      NUMERIC NOT NULL,
    spread_bps        FLOAT64 NOT NULL,
    tier_id           STRING(36),
    tier_name         STRING(40),
    markup_bps        FLOAT64,
    is_locked         BOOL NOT NULL,
    tier_metadata     JSON,
    valid_until_dt    DATE NOT NULL,
    quoted_at         TIMESTAMP NOT NULL
) PRIMARY KEY (quote_id);

-- 9. N:M <- pp_transactions + pp_ledger_entries (payment event - Wide Table: 32 Columns)
CREATE TABLE pp_payment_events (
    txn_id              STRING(36) NOT NULL,
    wallet_id           STRING(36) NOT NULL,
    merchant_id         STRING(36) NOT NULL,
    order_ref           STRING(64),
    counterparty        STRING(255) NOT NULL,
    counterparty_email  STRING(255),
    counterparty_country STRING(2),
    txn_type            STRING(30) NOT NULL,
    txn_channel         STRING(30) NOT NULL,
    payment_rail        STRING(30) NOT NULL,
    currency_code       STRING(3) NOT NULL,
    settlement_currency STRING(3),
    fx_rate_applied     NUMERIC,
    gross_amount        NUMERIC NOT NULL,
    fee_amount          NUMERIC NOT NULL,
    tax_amount          NUMERIC NOT NULL,
    net_settlement_amt  NUMERIC NOT NULL,
    risk_score          FLOAT64 NOT NULL,
    fraud_flag          BOOL NOT NULL,
    is_cross_border     BOOL NOT NULL,
    is_recurring        BOOL NOT NULL,
    txn_status          STRING(20) NOT NULL,
    failure_code        STRING(40),
    failure_reason      STRING(255),
    idempotency_key     STRING(64) NOT NULL,
    ip_address          STRING(45),
    user_agent          STRING(255),
    device_fingerprint  STRING(128),
    metadata_json       JSON,
    value_date          DATE NOT NULL,
    settled_at          TIMESTAMP,
    created_at          TIMESTAMP NOT NULL
) PRIMARY KEY (txn_id);

-- 10. N:M <- pp_transactions + pp_ledger_entries (settlement entry)
CREATE TABLE pp_settlement_entries (
    entry_id          STRING(36) NOT NULL,
    txn_id            STRING(36) NOT NULL,
    account_code      STRING(30) NOT NULL,
    entry_type        STRING(20) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    net_amount        NUMERIC NOT NULL,
    running_balance   NUMERIC NOT NULL,
    gl_batch_num      INT64 NOT NULL,
    is_reconciled     BOOL NOT NULL,
    posting_date      DATE NOT NULL,
    posted_at         TIMESTAMP NOT NULL
) PRIMARY KEY (entry_id);

-- 11. N:M <- pp_transactions + pp_ledger_entries (reconciliation link)
CREATE TABLE pp_reconciliation_links (
    txn_id            STRING(36) NOT NULL,
    entry_id          STRING(36) NOT NULL,
    currency_code     STRING(3) NOT NULL,
    gross_amount      NUMERIC NOT NULL,
    fee_amount        NUMERIC NOT NULL,
    net_amount        NUMERIC NOT NULL,
    is_reconciled     BOOL NOT NULL,
    reconcile_meta    JSON,
    value_date        DATE NOT NULL,
    posted_at         TIMESTAMP NOT NULL
) PRIMARY KEY (txn_id, entry_id);
