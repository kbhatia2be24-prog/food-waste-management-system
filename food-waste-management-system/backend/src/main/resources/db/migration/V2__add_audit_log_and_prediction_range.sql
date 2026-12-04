-- Sprint 1 additions.
-- Portable SQL only: the same file runs on MySQL 8 and on H2 in MySQL compatibility mode during tests.

-- The admin audit trail. V1 had no table for it, so every privileged action was unrecorded.
CREATE TABLE audit_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT,
    action VARCHAR(60) NOT NULL,
    entity_type VARCHAR(60),
    entity_id VARCHAR(60),
    detail VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_log_actor FOREIGN KEY (actor_user_id) REFERENCES users (id)
);

CREATE INDEX idx_audit_log_created_at ON audit_log (created_at);

-- The model returns a confidence interval around predicted attendance. V1 stored only the point
-- estimate, so the range the UI shows had nowhere to live.
ALTER TABLE predictions ADD COLUMN range_low INT;
ALTER TABLE predictions ADD COLUMN range_high INT;
