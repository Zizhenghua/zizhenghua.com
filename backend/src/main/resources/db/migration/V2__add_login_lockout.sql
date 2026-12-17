-- V2__add_login_lockout.sql
-- 加登录失败锁定字段
-- 数据库已手动执行过 ALTER TABLE，这里用 IF NOT EXISTS 保证兼容

ALTER TABLE users ADD COLUMN IF NOT EXISTS failed_login_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS locked_until TIMESTAMP;