ALTER TABLE schedulers
    DROP CONSTRAINT IF EXISTS ck_schedulers_execution_status;

ALTER TABLE schedulers
    DROP COLUMN IF EXISTS last_execution_status,
    DROP COLUMN IF EXISTS last_execution_message,
    DROP COLUMN IF EXISTS last_execution_complete_time,
    DROP COLUMN IF EXISTS execution_lock_token,
    DROP COLUMN IF EXISTS execution_lock_expires_at;

