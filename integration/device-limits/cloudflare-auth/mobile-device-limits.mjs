// Staging-only mobile lease API. Account identity is verified by caller.
const valid=v=>typeof v==='string'&&/^[a-f0-9]{64}$/.test(v);
const hash=async v=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(v))),b=>b.toString(16).padStart(2,'0')).join('');
const lease=7*24*60*60*1000;
export function safeDeviceName(value,fallback='Android phone'){
 return typeof value==='string' ? value.replace(/[\x00-\x1f\x7f]/g,' ').trim().slice(0,80)||fallback : fallback;
}
export async function mobileDeviceRoute(db,path,uid,x,now,json){
 if(path.endsWith('/list')){
   const r=await db.prepare('SELECT device_id,device_name,last_seen,expires_at FROM mobile_device_sessions WHERE uid=? AND revoked_at IS NULL AND expires_at>? ORDER BY last_seen DESC').bind(uid,now).all();
   return json({devices:r.results.map(v=>({deviceId:v.device_id,deviceName:v.device_name,lastSeen:v.last_seen,expiresAt:v.expires_at})),limit:2});
 }
 if(path.endsWith('/revoke')){
   if(x.confirm!==true||!valid(x.deviceId))return json({error:'INVALID_REQUEST'},400);
   const r=await db.prepare('UPDATE mobile_device_sessions SET revoked_at=? WHERE uid=? AND device_id=? AND revoked_at IS NULL').bind(now,uid,x.deviceId).run();
   return json({revoked:r.meta.changes===1});
 }
 if(!valid(x.installationSecret))return json({error:'INVALID_DEVICE'},400);
 const deviceId=await hash(x.installationSecret);
 if(path.endsWith('/release')){
   const r=await db.prepare('DELETE FROM mobile_device_sessions WHERE uid=? AND device_id=?').bind(uid,deviceId).run();
   return json({released:r.meta.changes===1});
 }
 if(!path.endsWith('/claim'))return json({error:'NOT_FOUND'},404);
 // A revoked installation must explicitly sign in with a fresh session identity.
 // Conditional INSERT/UPSERT is one atomic SQL statement, not count-then-write.
 const name=safeDeviceName(x.deviceName);
 const row=await db.prepare(`INSERT INTO mobile_device_sessions(uid,device_id,device_name,last_seen,expires_at)
 SELECT ?,?,?,?,? WHERE
 (EXISTS(SELECT 1 FROM mobile_device_sessions WHERE uid=? AND device_id=? AND revoked_at IS NULL AND expires_at>?)
 OR (SELECT COUNT(*) FROM mobile_device_sessions WHERE uid=? AND revoked_at IS NULL AND expires_at>?)<2)
 ON CONFLICT(uid,device_id) DO UPDATE SET device_name=excluded.device_name,last_seen=excluded.last_seen,expires_at=excluded.expires_at
 WHERE mobile_device_sessions.revoked_at IS NULL
 RETURNING device_id,expires_at`).bind(uid,deviceId,name,now,now+lease,uid,deviceId,now,uid,now).first();
 return row?json({accepted:true,deviceId:row.device_id,expiresAt:row.expires_at}):json({error:'MOBILE_LIMIT_OR_REVOKED'},409);
}
