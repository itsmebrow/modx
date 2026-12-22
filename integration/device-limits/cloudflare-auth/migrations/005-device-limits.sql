-- Staging database only. Back up before applying once.
ALTER TABLE tv_login_sessions ADD COLUMN device_name TEXT NOT NULL DEFAULT 'Android TV';
CREATE TABLE mobile_device_sessions (
 uid TEXT NOT NULL, device_id TEXT NOT NULL, device_name TEXT NOT NULL,
 last_seen INTEGER NOT NULL, expires_at INTEGER NOT NULL, revoked_at INTEGER,
 PRIMARY KEY(uid,device_id)
);
CREATE INDEX mobile_device_active ON mobile_device_sessions(uid,expires_at,revoked_at);
