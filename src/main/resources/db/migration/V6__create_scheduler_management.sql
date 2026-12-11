CREATE TABLE IF NOT EXISTS schedulers (
    id BIGSERIAL PRIMARY KEY,
    scheduler_name VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL,
    last_execution_time TIMESTAMP WITH TIME ZONE,
    next_execution_time TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_schedulers_scheduler_name UNIQUE (scheduler_name),
    CONSTRAINT ck_schedulers_status CHECK (status IN ('ENABLED', 'DISABLED'))
);

CREATE INDEX IF NOT EXISTS idx_schedulers_status ON schedulers(status);
CREATE INDEX IF NOT EXISTS idx_schedulers_next_execution_time ON schedulers(next_execution_time);

INSERT INTO m_application_properties (key, value)
SELECT 'SCHEDULERS_STATUS', 'ENABLE'
WHERE NOT EXISTS (
    SELECT 1 FROM m_application_properties WHERE key = 'SCHEDULERS_STATUS'
);