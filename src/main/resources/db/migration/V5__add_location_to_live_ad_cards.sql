ALTER TABLE live_ad_cards
    ADD COLUMN latitude NUMERIC(10, 7),
    ADD COLUMN longitude NUMERIC(10, 7);

CREATE INDEX IF NOT EXISTS idx_live_ad_cards_coordinates
    ON live_ad_cards(latitude, longitude);

UPDATE live_ad_cards card
SET latitude = quote.latitude,
    longitude = quote.longitude
FROM ad_quotes quote
WHERE quote.id = CAST(card.quote_ref AS BIGINT)
  AND quote.property_location_consent = TRUE;
