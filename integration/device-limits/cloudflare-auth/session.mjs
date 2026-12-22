// Internal D1 session operations. No HTTP login routes are exposed yet.
const TTL_MS = 5 * 60 * 1000;
const hex = bytes => Array.from(bytes, b => b.toString(16).padStart(2,"0")).join("");
const random = () => hex(crypto.getRandomValues(new Uint8Array(32)));
const digest = async value => hex(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(value))));
const valid = value => typeof value === "string" && /^[a-f0-9]{64}$/.test(value);

export async function createSession(db, now = Date.now(), deviceName = 'Android TV') {
  const sessionId = random();
  const deviceSecret = random();
  const expiresAt = now + TTL_MS;
  await db.prepare("INSERT INTO tv_login_sessions (session_id, device_secret_hash, status, created_at, expires_at, device_name) VALUES (?, ?, 'pending', ?, ?, ?)")
    .bind(sessionId, await digest(deviceSecret), now, expiresAt, deviceName).run();
  // Only sessionId belongs in the QR; deviceSecret stays on the TV.
  return {sessionId, deviceSecret, expiresAt};
}

// verifiedUid must be derived exclusively from server-side Firebase verification.
// Never pass a UID provided by the mobile request body.
export async function approveSession(db, sessionId, verifiedUid, now = Date.now()) {
  if (!valid(sessionId) || typeof verifiedUid !== "string" || !verifiedUid || verifiedUid.length > 128) return false;
  const result = await db.prepare("UPDATE tv_login_sessions SET status = 'approved', approved_uid = ? WHERE session_id = ? AND status = 'pending' AND expires_at > ?")
    .bind(verifiedUid, sessionId, now).run();
  return result.meta.changes === 1;
}

export async function readSession(db, sessionId, deviceSecret, now = Date.now()) {
  if (!valid(sessionId) || !valid(deviceSecret)) return null;
  const row = await db.prepare("SELECT status, expires_at FROM tv_login_sessions WHERE session_id = ? AND device_secret_hash = ? AND expires_at > ?")
    .bind(sessionId, await digest(deviceSecret), now).first();
  return row ? {status: row.status, expiresAt: row.expires_at} : null;
}

// Atomic consumption; a second or concurrent request cannot consume the same session.
// The future trusted signing service must recheck the account before issuing a token.
export async function consumeSession(db, sessionId, deviceSecret, now = Date.now()) {
  if (!valid(sessionId) || !valid(deviceSecret)) return null;
  const row = await db.prepare("UPDATE tv_login_sessions SET status = 'consumed', consumed_at = ? WHERE session_id = ? AND device_secret_hash = ? AND status = 'approved' AND approved_uid IS NOT NULL AND expires_at > ? RETURNING approved_uid")
    .bind(now, sessionId, await digest(deviceSecret), now).first();
  return row?.approved_uid ?? null;
}
