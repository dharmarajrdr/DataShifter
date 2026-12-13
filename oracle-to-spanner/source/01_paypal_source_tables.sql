-- ============================================================================
-- Oracle Source DDL: PayPal Payments Use Case (10 Tables)
-- Prefix: pp_ (PayPal)
-- Column counts: 15-20 columns per table; pp_transactions has 36 columns
-- Data Types: VARCHAR2, CHAR, NUMBER, INTEGER, DATE, TIMESTAMP,
--             TIMESTAMP WITH TIME ZONE, CLOB, RAW
-- ============================================================================

-- 1. 1:1 -> pp_wallet_accounts (17 columns)
CREATE TABLE pp_wallets (
    wallet_id         VARCHAR2(36) PRIMARY KEY,
    account_uuid      RAW(16) NOT NULL,
    owner_email       VARCHAR2(255) NOT NULL,
    owner_name        VARCHAR2(150) NOT NULL,
    phone_number      VARCHAR2(24),
    country_code      CHAR(2) NOT NULL,
    currency_code     CHAR(3) NOT NULL,
    balance_amount    NUMBER(18, 2) DEFAULT 0 NOT NULL,
    reserved_amount   NUMBER(18, 2) DEFAULT 0 NOT NULL,
    daily_limit       NUMBER(18, 2) DEFAULT 10000 NOT NULL,
    monthly_limit     NUMBER(18, 2) DEFAULT 100000 NOT NULL,
    kyc_level         INTEGER DEFAULT 1 NOT NULL,
    is_verified       NUMBER(1) DEFAULT 0 NOT NULL,
    is_frozen         NUMBER(1) DEFAULT 0 NOT NULL,
    wallet_status     VARCHAR2(20) NOT NULL,
    last_activity_dt  DATE,
    created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 2. 1:1 -> pp_funding_instruments (16 columns)
CREATE TABLE pp_payment_methods (
    method_id         VARCHAR2(36) PRIMARY KEY,
    wallet_id         VARCHAR2(36) NOT NULL,
    method_type       VARCHAR2(30) NOT NULL,
    provider_name     VARCHAR2(60) NOT NULL,
    card_brand        VARCHAR2(30),
    masked_number     VARCHAR2(32),
    bank_routing_num  VARCHAR2(20),
    billing_country   CHAR(2),
    billing_zip       VARCHAR2(16),
    expiry_date       DATE,
    is_default        NUMBER(1) DEFAULT 0 NOT NULL,
    is_active         NUMBER(1) DEFAULT 1 NOT NULL,
    is_verified       NUMBER(1) DEFAULT 0 NOT NULL,
    risk_score        NUMBER(5, 2) DEFAULT 0 NOT NULL,
    verification_meta CLOB,
    created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 3. 1:N -> pp_payout_headers, pp_payout_audit_trail (16 columns)
CREATE TABLE pp_payout_batches (
    batch_id          VARCHAR2(36) PRIMARY KEY,
    merchant_id       VARCHAR2(36) NOT NULL,
    batch_reference   VARCHAR2(64) NOT NULL,
    total_amount      NUMBER(18, 2) NOT NULL,
    fee_total         NUMBER(18, 2) DEFAULT 0 NOT NULL,
    net_payout_amount NUMBER(18, 2) NOT NULL,
    item_count        INTEGER NOT NULL,
    failed_count      INTEGER DEFAULT 0 NOT NULL,
    currency_code     CHAR(3) NOT NULL,
    payout_rail       VARCHAR2(30) NOT NULL,
    batch_status      VARCHAR2(20) NOT NULL,
    initiated_by      VARCHAR2(120) NOT NULL,
    approved_by       VARCHAR2(120),
    settlement_date   DATE NOT NULL,
    notes             CLOB,
    initiated_at      TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 4. 1:N -> pp_invoice_records, pp_invoice_tax_lines (17 columns)
CREATE TABLE pp_merchant_invoices (
    invoice_id        VARCHAR2(36) PRIMARY KEY,
    merchant_id       VARCHAR2(36) NOT NULL,
    invoice_number    VARCHAR2(40) NOT NULL,
    customer_name     VARCHAR2(150),
    customer_email    VARCHAR2(255) NOT NULL,
    billing_country   CHAR(2),
    currency_code     CHAR(3) NOT NULL,
    subtotal_amount   NUMBER(18, 2) NOT NULL,
    discount_amount   NUMBER(18, 2) DEFAULT 0 NOT NULL,
    tax_amount        NUMBER(18, 2) NOT NULL,
    total_due_amount  NUMBER(18, 2) NOT NULL,
    tax_rate_pct      NUMBER(6, 3) DEFAULT 0 NOT NULL,
    tax_jurisdiction  VARCHAR2(64) NOT NULL,
    invoice_status    VARCHAR2(20) NOT NULL,
    due_date          DATE NOT NULL,
    memo_text         CLOB,
    issued_at         TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 5. N:1 -> pp_dispute_cases (with pp_chargeback_evidence) (16 columns)
CREATE TABLE pp_chargeback_claims (
    claim_id          VARCHAR2(36) PRIMARY KEY,
    transaction_ref   VARCHAR2(36) NOT NULL,
    merchant_id       VARCHAR2(36) NOT NULL,
    buyer_email       VARCHAR2(255),
    reason_code       VARCHAR2(50) NOT NULL,
    reason_category   VARCHAR2(40),
    network_name      VARCHAR2(30) NOT NULL,
    currency_code     CHAR(3) NOT NULL,
    disputed_amount   NUMBER(18, 2) NOT NULL,
    fee_amount        NUMBER(18, 2) DEFAULT 0 NOT NULL,
    claim_status      VARCHAR2(20) NOT NULL,
    assigned_analyst  VARCHAR2(120),
    respond_by_date   DATE NOT NULL,
    is_fraud_suspected NUMBER(1) DEFAULT 0 NOT NULL,
    claim_summary     CLOB,
    opened_at         TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 6. N:1 -> pp_dispute_cases (with pp_chargeback_claims) (15 columns)
CREATE TABLE pp_chargeback_evidence (
    evidence_id       VARCHAR2(36) PRIMARY KEY,
    claim_id          VARCHAR2(36) NOT NULL,
    submitted_by      VARCHAR2(120) NOT NULL,
    submitter_role    VARCHAR2(30),
    document_type     VARCHAR2(50) NOT NULL,
    document_title    VARCHAR2(150),
    document_url      VARCHAR2(512) NOT NULL,
    file_size_bytes   INTEGER NOT NULL,
    checksum_sha256   RAW(32),
    mime_type         VARCHAR2(80) NOT NULL,
    verification_stat VARCHAR2(20) DEFAULT 'PENDING' NOT NULL,
    is_accepted       NUMBER(1) DEFAULT 0 NOT NULL,
    reviewer_notes    CLOB,
    reviewed_at       TIMESTAMP,
    submitted_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 7. N:1 -> pp_currency_conversions (with pp_fx_rate_tiers) (15 columns)
CREATE TABLE pp_fx_quotes (
    quote_id          VARCHAR2(36) PRIMARY KEY,
    base_currency     CHAR(3) NOT NULL,
    quote_currency    CHAR(3) NOT NULL,
    spot_rate         NUMBER(18, 6) NOT NULL,
    inverse_rate      NUMBER(18, 6) NOT NULL,
    bid_rate          NUMBER(18, 6),
    ask_rate          NUMBER(18, 6),
    spread_bps        NUMBER(10, 2) NOT NULL,
    source_feed       VARCHAR2(50) NOT NULL,
    feed_region       VARCHAR2(30),
    is_locked         NUMBER(1) DEFAULT 0 NOT NULL,
    quote_status      VARCHAR2(20) DEFAULT 'ACTIVE' NOT NULL,
    valid_until_dt    DATE NOT NULL,
    expires_at        TIMESTAMP WITH TIME ZONE,
    quoted_at         TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 8. N:1 -> pp_currency_conversions (with pp_fx_quotes) (15 columns)
CREATE TABLE pp_fx_rate_tiers (
    tier_id           VARCHAR2(36) PRIMARY KEY,
    quote_id          VARCHAR2(36) NOT NULL,
    tier_name         VARCHAR2(40) NOT NULL,
    tier_code         VARCHAR2(20),
    customer_segment  VARCHAR2(40),
    min_volume        NUMBER(18, 2) NOT NULL,
    max_volume        NUMBER(18, 2),
    markup_bps        NUMBER(10, 2) NOT NULL,
    flat_fee          NUMBER(18, 2) DEFAULT 0 NOT NULL,
    currency_code     CHAR(3) DEFAULT 'USD' NOT NULL,
    priority_order    INTEGER NOT NULL,
    is_active         NUMBER(1) DEFAULT 1 NOT NULL,
    created_by        VARCHAR2(120),
    effective_from    TIMESTAMP NOT NULL,
    effective_to      TIMESTAMP
);

-- 9. N:M -> pp_payment_events, pp_settlement_entries, pp_reconciliation_links (Wide Table: 36 Columns)
CREATE TABLE pp_transactions (
    txn_id               VARCHAR2(36) PRIMARY KEY,
    wallet_id            VARCHAR2(36) NOT NULL,
    merchant_id          VARCHAR2(36) NOT NULL,
    order_ref            VARCHAR2(64),
    external_ref         VARCHAR2(64),
    counterparty         VARCHAR2(255) NOT NULL,
    counterparty_email   VARCHAR2(255),
    counterparty_country CHAR(2),
    txn_type             VARCHAR2(30) NOT NULL,
    txn_channel          VARCHAR2(30) NOT NULL,
    payment_rail         VARCHAR2(30) NOT NULL,
    card_network         VARCHAR2(20),
    currency_code        CHAR(3) NOT NULL,
    settlement_currency  CHAR(3),
    fx_rate_applied      NUMBER(18, 6),
    gross_amount         NUMBER(18, 2) NOT NULL,
    fee_amount           NUMBER(18, 2) NOT NULL,
    tax_amount           NUMBER(18, 2) DEFAULT 0 NOT NULL,
    discount_amount      NUMBER(18, 2) DEFAULT 0 NOT NULL,
    net_settlement_amt   NUMBER(18, 2) NOT NULL,
    risk_score           NUMBER(5, 2) DEFAULT 0 NOT NULL,
    fraud_flag           NUMBER(1) DEFAULT 0 NOT NULL,
    is_cross_border      NUMBER(1) DEFAULT 0 NOT NULL,
    is_recurring         NUMBER(1) DEFAULT 0 NOT NULL,
    is_3ds_verified      NUMBER(1) DEFAULT 0 NOT NULL,
    txn_status           VARCHAR2(20) NOT NULL,
    failure_code         VARCHAR2(40),
    failure_reason       VARCHAR2(255),
    idempotency_key      VARCHAR2(64) NOT NULL,
    ip_address           VARCHAR2(45),
    user_agent           VARCHAR2(255),
    device_fingerprint   VARCHAR2(128),
    metadata_json        CLOB,
    value_date           DATE NOT NULL,
    settled_at           TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 10. N:M -> pp_payment_events, pp_settlement_entries, pp_reconciliation_links (16 columns)
CREATE TABLE pp_ledger_entries (
    entry_id          VARCHAR2(36) PRIMARY KEY,
    txn_id            VARCHAR2(36) NOT NULL,
    wallet_id         VARCHAR2(36),
    account_code      VARCHAR2(30) NOT NULL,
    cost_center       VARCHAR2(30),
    entry_type        VARCHAR2(20) NOT NULL,
    currency_code     CHAR(3) NOT NULL,
    net_amount        NUMBER(18, 2) NOT NULL,
    running_balance   NUMBER(18, 2) NOT NULL,
    gl_batch_num      INTEGER NOT NULL,
    fiscal_period     VARCHAR2(10),
    is_reconciled     NUMBER(1) DEFAULT 0 NOT NULL,
    is_reversed       NUMBER(1) DEFAULT 0 NOT NULL,
    entry_memo        VARCHAR2(255),
    posting_date      DATE NOT NULL,
    posted_at         TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);
