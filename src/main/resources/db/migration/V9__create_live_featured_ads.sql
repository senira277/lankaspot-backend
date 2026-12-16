CREATE TABLE IF NOT EXISTS live_featured_ads (
    id BIGSERIAL PRIMARY KEY,
    quote_ref BIGINT NOT NULL UNIQUE REFERENCES ad_quotes(id),
    advertisement_id BIGINT REFERENCES advertisements(id),
    status VARCHAR(20) NOT NULL DEFAULT 'RESERVED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expire_at TIMESTAMP,
    reserve_lock_expire_at TIMESTAMP,
    CONSTRAINT ck_live_featured_ads_status
        CHECK (status IN ('ACTIVE', 'RESERVED', 'EXPIRED'))
);

CREATE INDEX IF NOT EXISTS idx_live_featured_ads_active_expiry
    ON live_featured_ads(status, expire_at);
CREATE INDEX IF NOT EXISTS idx_live_featured_ads_reservation_expiry
    ON live_featured_ads(status, reserve_lock_expire_at);

INSERT INTO m_application_properties (key, value)
SELECT 'MAX_ACTIVE_FEATURED_ADS', '5'
WHERE NOT EXISTS (
    SELECT 1 FROM m_application_properties WHERE key = 'MAX_ACTIVE_FEATURED_ADS'
);
