CREATE TABLE IF NOT EXISTS analytics_processed_event_ids (
    event_id UUID PRIMARY KEY
);

INSERT INTO analytics_processed_event_ids(event_id)
SELECT event_id
FROM analytics_events
ON CONFLICT (event_id) DO NOTHING;

DROP TABLE analytics_events;
