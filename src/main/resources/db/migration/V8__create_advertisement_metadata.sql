CREATE TABLE IF NOT EXISTS advertisement_metadata (
    id BIGSERIAL PRIMARY KEY,
    advertisement_ref UUID NOT NULL UNIQUE,
    total_views BIGINT NOT NULL DEFAULT 0,
    total_unique_views BIGINT NOT NULL DEFAULT 0,
    total_contact_retrievals BIGINT NOT NULL DEFAULT 0,
    total_engagement_time BIGINT NOT NULL DEFAULT 0,
    last_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_advertisement_metadata_ref
        FOREIGN KEY (advertisement_ref) REFERENCES advertisements(advertisement_ref)
);

CREATE INDEX IF NOT EXISTS idx_advertisement_metadata_ref
    ON advertisement_metadata (advertisement_ref);

