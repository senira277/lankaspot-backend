ALTER TABLE payment_registry
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(30);

ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS receipt_public_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS receipt_resource_type VARCHAR(20),
    ADD COLUMN IF NOT EXISTS receipt_uploaded_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS receipt_uploaded_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS receipt_paid_amount NUMERIC(15, 2);

INSERT INTO ledger_accounts (code, name, account_type, is_active)
SELECT 'BANK_TRANSFER_CLEARING', 'Bank Transfer Clearing', 'ASSET', TRUE
WHERE NOT EXISTS (SELECT 1 FROM ledger_accounts WHERE code = 'BANK_TRANSFER_CLEARING');

INSERT INTO m_application_properties (key, value)
SELECT 'ADMIN_BANK_TRANSFER_FULFILLMENT_BEFORE_RECEIPT', 'ON'
WHERE NOT EXISTS (
    SELECT 1 FROM m_application_properties
    WHERE key = 'ADMIN_BANK_TRANSFER_FULFILLMENT_BEFORE_RECEIPT'
);
