// Internal CineFlix-only TV sessions. Not wired to public Worker routes.
// These credentials cannot access Firebase or confer admin privileges.
const SESSION_TTL = 7 * 24 * 60 * 60 * 1000;
const valid = value => typeof value === 'string' && /^[a-f0-9]{64}$/.test(value);
const hex = bytes => Array.from(bytes, b => b.toString(16).padStart(2,'0')).join('');
const digest = async value => hex(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value))));
const random = () => hex(crypto.getRandomValues(new Uint8Array(32)));

// Only call after the mobile account was independently verified and explicitly
// approved this pairing. No UID comes from the TV or a request body.
// The same pairing may never issue another credential, including on retry.
export async function exchangeApprovedPairing(db, sessionId, deviceSecret, now = Date.now()) {
  if (!valid(sessionId) || !valid(deviceSecret)) return null;
  const token = random();
  const expiresAt = now + SESSION_TTL;
  const row = await db.prepare(`UPDATE tv_login_sessions
    SET status='consumed', consumed_at=?, tv_token_hash=?, tv_expires_at=?
    WHERE session_id=? AND device_secret_hash=? AND status='approved'
      AND approved_uid IS NOT NULL AND expires_at>? AND tv_token_hash IS NULL
      AND NOT EXISTS (SELECT 1 FROM tv_login_sessions AS other WHERE other.approved_uid=tv_login_sessions.approved_uid AND other.session_id<>tv_login_sessions.session_id AND other.status='consumed' AND other.tv_token_hash IS NOT NULL AND other.tv_revoked_at IS NULL AND other.tv_expires_at>?)
    RETURNING session_id`)
    .bind(now, await digest(token), expiresAt, sessionId, await digest(deviceSecret), now, now).first();
  return row ? {token, expiresAt} : null;
}

// Server-only account identity. Never accept the account UID from the TV.
export async function authenticateTv(db, token, now = Date.now()) {
  if (!valid(token)) return null;
  const row = await db.prepare(`SELECT session_id, approved_uid, tv_expires_at
    FROM tv_login_sessions WHERE tv_token_hash=? AND status='consumed'
      AND tv_revoked_at IS NULL AND tv_expires_at>? AND approved_uid IS NOT NULL`)
    .bind(await digest(token), now).first();
  return row ? {sessionId:row.session_id, uid:row.approved_uid, expiresAt:row.tv_expires_at} : null;
}

export async function logoutTv(db, token, now = Date.now()) {
  if (!valid(token)) return false;
  const result = await db.prepare(`UPDATE tv_login_sessions SET tv_revoked_at=?
    WHERE tv_token_hash=? AND status='consumed' AND tv_revoked_at IS NULL AND tv_expires_at>?`)
    .bind(now, await digest(token), now).run();
  return result.meta.changes === 1;
}

// Caller must derive verifiedUid exclusively from verified mobile authentication.
export async function unlinkAllTv(db, verifiedUid, now = Date.now()) {
  if (typeof verifiedUid !== 'string' || !verifiedUid || verifiedUid.length > 128) return 0;
  const result = await db.prepare(`UPDATE tv_login_sessions SET tv_revoked_at=?
    WHERE approved_uid=? AND status='consumed' AND tv_token_hash IS NOT NULL
      AND tv_revoked_at IS NULL AND tv_expires_at>?`)
    .bind(now, verifiedUid, now).run();
  return result.meta.changes;
}
