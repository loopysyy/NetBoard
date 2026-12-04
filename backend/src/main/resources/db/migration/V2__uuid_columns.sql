-- Align UUID columns with the JPA mapping (VARCHAR) so Hibernate schema validation
-- (ddl-auto=validate) accepts the schema on both fresh and upgraded databases.
ALTER TABLE tasks MODIFY COLUMN id VARCHAR(36) NOT NULL;
ALTER TABLE audit_log MODIFY COLUMN task_id VARCHAR(36) NOT NULL;