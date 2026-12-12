-- ============================================================================
-- Oracle Source DDL: PayPal Payments Use Case (10 Tables)
-- ============================================================================

-- 1. 1:1 -> sp_wallet_accounts
CREATE TABLE pp_wallets (
    wallet_id       VARCHAR2(36) PRIMARY KEY,
    owner_email     VARCHAR2(255) NOT NULL,
    currency_code   VARCHAR2(3) NOT NULL,
    balance_amount  NUMBER(18, 2) DEFAULT 0 NOT NULL,
    wallet_status   VARCHAR2(20) NOT NULL,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 2. 1:1 -> sp_funding_instruments
CREATE TABLE pp_payment_methods (
    method_id       VARCHAR2(36) PRIMARY KEY,
    wallet_id       VARCHAR2(36) NOT NULL,
    method_type     VARCHAR2(30) NOT NULL,
    masked_number   VARCHAR2(32),
    is_default      NUMBER(1) DEFAULT 0 NOT NULL,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 3. 1:N -> sp_payout_headers, sp_payout_audit_trail
CREATE TABLE pp_payout_batches (
    batch_id        VARCHAR2(36) PRIMARY KEY,
    merchant_id     VARCHAR2(36) NOT NULL,
    total_amount    NUMBER(18, 2) NOT NULL,
    currency_code   VARCHAR2(3) NOT NULL,
    batch_status    VARCHAR2(20) NOT NULL,
    initiated_by    VARCHAR2(120) NOT NULL,
    initiated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 4. 1:N -> sp_invoice_records, sp_invoice_tax_lines
CREATE TABLE pp_merchant_invoices (
    invoice_id      VARCHAR2(36) PRIMARY KEY,
    merchant_id     VARCHAR2(36) NOT NULL,
    subtotal_amount NUMBER(18, 2) NOT NULL,
    tax_amount      NUMBER(18, 2) NOT NULL,
    tax_jurisdiction VARCHAR2(64) NOT NULL,
    invoice_status  VARCHAR2(20) NOT NULL,
    issued_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 5. N:1 -> sp_dispute_cases (with pp_chargeback_evidence)
CREATE TABLE pp_chargeback_claims (
    claim_id        VARCHAR2(36) PRIMARY KEY,
    transaction_ref VARCHAR2(36) NOT NULL,
    reason_code     VARCHAR2(50) NOT NULL,
    disputed_amount NUMBER(18, 2) NOT NULL,
    claim_status    VARCHAR2(20) NOT NULL,
    opened_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 6. N:1 -> sp_dispute_cases (with pp_chargeback_claims)
CREATE TABLE pp_chargeback_evidence (
    evidence_id     VARCHAR2(36) PRIMARY KEY,
    claim_id        VARCHAR2(36) NOT NULL,
    document_type   VARCHAR2(50) NOT NULL,
    document_url    VARCHAR2(512) NOT NULL,
    submitted_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 7. N:1 -> sp_currency_conversions (with pp_fx_rate_tiers)
CREATE TABLE pp_fx_quotes (
    quote_id        VARCHAR2(36) PRIMARY KEY,
    base_currency   VARCHAR2(3) NOT NULL,
    quote_currency  VARCHAR2(3) NOT NULL,
    spot_rate       NUMBER(18, 6) NOT NULL,
    quoted_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 8. N:1 -> sp_currency_conversions (with pp_fx_quotes)
CREATE TABLE pp_fx_rate_tiers (
    tier_id         VARCHAR2(36) PRIMARY KEY,
    quote_id        VARCHAR2(36) NOT NULL,
    tier_name       VARCHAR2(40) NOT NULL,
    markup_bps      NUMBER(10, 2) NOT NULL,
    effective_from  TIMESTAMP NOT NULL
);

-- 9. N:M -> sp_payment_events, sp_settlement_entries, sp_reconciliation_links (with pp_ledger_entries)
CREATE TABLE pp_transactions (
    txn_id          VARCHAR2(36) PRIMARY KEY,
    wallet_id       VARCHAR2(36) NOT NULL,
    counterparty    VARCHAR2(255) NOT NULL,
    gross_amount    NUMBER(18, 2) NOT NULL,
    fee_amount      NUMBER(18, 2) NOT NULL,
    txn_status      VARCHAR2(20) NOT NULL,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 10. N:M -> sp_payment_events, sp_settlement_entries, sp_reconciliation_links (with pp_transactions)
CREATE TABLE pp_ledger_entries (
    entry_id        VARCHAR2(36) PRIMARY KEY,
    txn_id          VARCHAR2(36) NOT NULL,
    entry_type      VARCHAR2(20) NOT NULL,
    net_amount      NUMBER(18, 2) NOT NULL,
    posted_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);
